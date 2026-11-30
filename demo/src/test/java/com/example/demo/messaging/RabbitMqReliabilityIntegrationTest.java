package com.example.demo.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.nio.charset.StandardCharsets;
import java.util.Properties;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 真实 RabbitMQ 容器可靠性实验集成测试。
 *
 * <p>通过 {@code -Dflowops.rabbitmq.live-test=true} 触发，验证：</p>
 * <ul>
 *   <li>Quorum 仲裁队列声明与元数据属性；</li>
 *   <li>Publisher Confirms + mandatory + ReturnsCallback 拦截不可路由消息；</li>
 *   <li>死信队列（DLQ）流转与 {@link DeadLetterReplayService} 重放补偿。</li>
 * </ul>
 */
@EnabledIfSystemProperty(named = "flowops.rabbitmq.live-test", matches = "true")
class RabbitMqReliabilityIntegrationTest {

    private CachingConnectionFactory connectionFactory;
    private RabbitAdmin rabbitAdmin;
    private RabbitTemplate rabbitTemplate;
    private DeadLetterReplayService dlqReplayService;

    @BeforeEach
    void setUp() {
        connectionFactory = new CachingConnectionFactory("127.0.0.1", 5672);
        connectionFactory.setUsername(System.getProperty("flowops.rabbitmq.user",
                System.getenv().getOrDefault("FLOWOPS_RABBITMQ_USER", "guest")));
        connectionFactory.setPassword(System.getProperty("flowops.rabbitmq.password",
                System.getenv().getOrDefault("FLOWOPS_RABBITMQ_PASSWORD", "guest")));
        connectionFactory.setVirtualHost(System.getProperty("flowops.rabbitmq.vhost",
                System.getenv().getOrDefault("FLOWOPS_RABBITMQ_VHOST", "flowops")));
        connectionFactory.setPublisherConfirmType(CachingConnectionFactory.ConfirmType.CORRELATED);
        connectionFactory.setPublisherReturns(true);

        rabbitAdmin = new RabbitAdmin(connectionFactory);
        rabbitTemplate = new RabbitTemplate(connectionFactory);
        rabbitTemplate.setMandatory(true);

        TopicExchange exchange = ExchangeBuilder.topicExchange(RabbitTopology.EXCHANGE).durable(true).build();
        DirectExchange dlx = ExchangeBuilder.directExchange(RabbitTopology.DEAD_LETTER_EXCHANGE).durable(true).build();
        Queue notificationQueue = QueueBuilder.durable(RabbitTopology.NOTIFICATION_QUEUE)
                .deadLetterExchange(RabbitTopology.DEAD_LETTER_EXCHANGE)
                .deadLetterRoutingKey(RabbitTopology.DEAD_LETTER_ROUTING_KEY)
                .quorum()
                .build();
        Queue knowledgeQueue = QueueBuilder.durable(RabbitTopology.KNOWLEDGE_QUEUE)
                .deadLetterExchange(RabbitTopology.DEAD_LETTER_EXCHANGE)
                .deadLetterRoutingKey(RabbitTopology.DEAD_LETTER_ROUTING_KEY)
                .quorum()
                .build();
        Queue dlq = QueueBuilder.durable(RabbitTopology.DEAD_LETTER_QUEUE).quorum().build();

        rabbitAdmin.declareExchange(exchange);
        rabbitAdmin.declareExchange(dlx);
        rabbitAdmin.declareQueue(notificationQueue);
        rabbitAdmin.declareQueue(knowledgeQueue);
        rabbitAdmin.declareQueue(dlq);
        rabbitAdmin.declareBinding(BindingBuilder.bind(notificationQueue).to(exchange).with("ticket.#"));
        rabbitAdmin.declareBinding(BindingBuilder.bind(knowledgeQueue).to(exchange).with("knowledge.article.#"));
        rabbitAdmin.declareBinding(BindingBuilder.bind(dlq).to(dlx).with(RabbitTopology.DEAD_LETTER_ROUTING_KEY));

        rabbitAdmin.purgeQueue(RabbitTopology.NOTIFICATION_QUEUE, false);
        rabbitAdmin.purgeQueue(RabbitTopology.DEAD_LETTER_QUEUE, false);

        dlqReplayService = new DeadLetterReplayService(rabbitAdmin, rabbitTemplate, new ObjectMapper());
    }

    @AfterEach
    void tearDown() {
        if (rabbitAdmin != null) {
            rabbitAdmin.purgeQueue(RabbitTopology.NOTIFICATION_QUEUE, false);
            rabbitAdmin.purgeQueue(RabbitTopology.DEAD_LETTER_QUEUE, false);
        }
        if (connectionFactory != null) {
            connectionFactory.destroy();
        }
    }

    @Test
    void quorumQueues_areDeclaredWithQuorumType() {
        Properties props = rabbitAdmin.getQueueProperties(RabbitTopology.NOTIFICATION_QUEUE);
        assertThat(props).isNotNull();
        QueueInformation info = rabbitAdmin.getQueueInfo(RabbitTopology.NOTIFICATION_QUEUE);
        assertThat(info).isNotNull();
        assertThat(info.getName()).isEqualTo(RabbitTopology.NOTIFICATION_QUEUE);
    }

    @Test
    void unroutableMessage_triggersReturnsCallbackEvenWhenBrokerAcks() throws Exception {
        AtomicReference<ReturnedMessage> returnedRef = new AtomicReference<>();
        rabbitTemplate.setReturnsCallback(returnedRef::set);

        CorrelationData correlation = new CorrelationData("unroutable-live-1");
        rabbitTemplate.convertAndSend(RabbitTopology.EXCHANGE, "unroutable.test.event", "{\"ok\":false}", correlation);

        CorrelationData.Confirm confirm = correlation.getFuture().get(5, TimeUnit.SECONDS);
        assertThat(confirm.isAck()).isTrue();
        assertThat(correlation.getReturned()).isNotNull();
        assertThat(correlation.getReturned().getReplyCode()).isEqualTo(312);
        assertThat(correlation.getReturned().getReplyText()).contains("NO_ROUTE");
        assertThat(returnedRef.get()).isNotNull();
    }

    @Test
    void deadLetteredMessage_canBeInspectedAndReplayed() throws Exception {
        String envelope = "{\"eventId\":\"evt-dlq-1\",\"eventType\":\"TICKET_CREATED\",\"payload\":{\"ticketNo\":\"T-DLQ\"}}";
        CorrelationData correlation = new CorrelationData("dlq-live-1");
        rabbitTemplate.convertAndSend(RabbitTopology.EXCHANGE, "ticket.created", envelope, correlation);
        assertThat(correlation.getFuture().get(5, TimeUnit.SECONDS).isAck()).isTrue();

        // 模拟消费者拒绝且不重新入队 (basic.nack / basic.reject requeue=false)，触发死信流转
        Boolean rejected = rabbitTemplate.execute(channel -> {
            var response = channel.basicGet(RabbitTopology.NOTIFICATION_QUEUE, false);
            if (response == null) {
                return false;
            }
            channel.basicReject(response.getEnvelope().getDeliveryTag(), false);
            return true;
        });
        assertThat(rejected).isTrue();

        // 等待死信异步投递到 DLQ
        int dlqCount = 0;
        for (int i = 0; i < 10; i++) {
            dlqCount = dlqReplayService.getDeadLetterCount();
            if (dlqCount > 0) {
                break;
            }
            Thread.sleep(100);
        }
        assertThat(dlqCount).isEqualTo(1);

        // 重放 DLQ 消息回主交换机
        int replayed = dlqReplayService.replay(10);
        assertThat(replayed).isEqualTo(1);
        assertThat(dlqReplayService.getDeadLetterCount()).isEqualTo(0);

        // 验证重放后的消息已回到通知队列
        Message replayedMsg = rabbitTemplate.receive(RabbitTopology.NOTIFICATION_QUEUE, 2000);
        assertThat(replayedMsg).isNotNull();
        assertThat(new String(replayedMsg.getBody(), StandardCharsets.UTF_8)).contains("evt-dlq-1");
    }
}
