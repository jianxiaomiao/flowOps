package com.example.demo.config;

import com.example.demo.messaging.RabbitTopology;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.amqp.RabbitTemplateCustomizer;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Slf4j
@Configuration
@ConditionalOnProperty(prefix = "flowops.messaging", name = "enabled", havingValue = "true")
/**
 * 声明 FlowOps 的 RabbitMQ 交换机、通知队列和死信队列。
 *
 * <p>仅当 {@code flowops.messaging.enabled=true} 时生效，便于本地未安装 RabbitMQ 时继续开发核心业务。</p>
 */
public class RabbitMqConfig {
    /**
     * @return 接收领域事件的持久化 Topic 交换机。
     */
    //Topic Exchange 可以根据“路由键”灵活分发不同事件。
    //durable(true) 表示持久化：RabbitMQ 重启后，这个交换机仍然存在。
    @Bean
    TopicExchange flowOpsExchange() {
        return ExchangeBuilder.topicExchange(RabbitTopology.EXCHANGE).durable(true).build();
    }

    /**
     * @return 接收消费失败消息的持久化死信交换机。
     */
    //当一条消息被消费者多次处理失败，并按配置拒绝或无法继续重试时，它不应该悄悄消失，而应该进入死信队列，等待人工排查或后续补偿。
    //这里使用 DirectExchange，因为死信只需要按一个固定路由键送去固定的异常队列，不需要 Topic 的复杂匹配能力。
    @Bean
    DirectExchange deadLetterExchange() {
        return ExchangeBuilder.directExchange(RabbitTopology.DEAD_LETTER_EXCHANGE).durable(true).build();
    }

    @Value("${flowops.messaging.quorum-queues:true}")
    private boolean quorumQueues;

    /**
     * @return 用于消费工单通知事件、并配置死信去向的持久化队列（默认使用 Quorum 仲裁队列）。
     */
    @Bean
    Queue notificationQueue() {
        QueueBuilder builder = QueueBuilder.durable(RabbitTopology.NOTIFICATION_QUEUE)
                .deadLetterExchange(RabbitTopology.DEAD_LETTER_EXCHANGE)
                .deadLetterRoutingKey(RabbitTopology.DEAD_LETTER_ROUTING_KEY);
        return quorumQueues ? builder.quorum().build() : builder.build();
    }

    @Bean
    Queue knowledgeQueue() {
        QueueBuilder builder = QueueBuilder.durable(RabbitTopology.KNOWLEDGE_QUEUE)
                .deadLetterExchange(RabbitTopology.DEAD_LETTER_EXCHANGE)
                .deadLetterRoutingKey(RabbitTopology.DEAD_LETTER_ROUTING_KEY);
        return quorumQueues ? builder.quorum().build() : builder.build();
    }

    /**
     * @return 保存多次消费失败消息的持久化死信队列。
     */
    @Bean
    Queue notificationDeadLetterQueue() {
        QueueBuilder builder = QueueBuilder.durable(RabbitTopology.DEAD_LETTER_QUEUE);
        return quorumQueues ? builder.quorum().build() : builder.build();
    }

    /**
     * 将 {@code ticket.#} 路由键的工单事件绑定到通知队列。
     *
     * @param notificationQueue 通知消费者监听的队列。
     * @param flowOpsExchange 发布工单领域事件的交换机。
     * @return 创建好的队列绑定关系。
     */
    @Bean
    Binding notificationBinding(Queue notificationQueue, TopicExchange flowOpsExchange) {
        return BindingBuilder.bind(notificationQueue).to(flowOpsExchange).with("ticket.#");
    }

    @Bean
    Binding knowledgeBinding(Queue knowledgeQueue, TopicExchange flowOpsExchange) {
        return BindingBuilder.bind(knowledgeQueue).to(flowOpsExchange).with("knowledge.article.#");
    }

    /**
     * 将死信交换机中的失败消息绑定到死信队列。
     *
     * @param notificationDeadLetterQueue 保存失败消息的队列。
     * @param deadLetterExchange 发布死信消息的交换机。
     * @return 创建好的死信队列绑定关系。
     */
    @Bean
    Binding deadLetterBinding(Queue notificationDeadLetterQueue, DirectExchange deadLetterExchange) {
        return BindingBuilder.bind(notificationDeadLetterQueue).to(deadLetterExchange)
                .with(RabbitTopology.DEAD_LETTER_ROUTING_KEY);
    }

    /**
     * 为 RabbitTemplate 开启 mandatory 并注册 ReturnsCallback，
     * 避免消息到达交换机但无法路由到任何队列时被 Broker 静默丢弃。
     */
    @Bean
    RabbitTemplateCustomizer rabbitTemplateReturnsCustomizer(ObjectProvider<MeterRegistry> meterRegistryProvider) {
        return rabbitTemplate -> {
            rabbitTemplate.setMandatory(true);
            rabbitTemplate.setReturnsCallback(returned -> {
                log.warn("RabbitMQ 消息未路由到任何队列: replyCode={} replyText={} exchange={} routingKey={}",
                        returned.getReplyCode(), returned.getReplyText(),
                        returned.getExchange(), returned.getRoutingKey());
                MeterRegistry registry = meterRegistryProvider.getIfAvailable();
                if (registry != null) {
                    registry.counter("flowops.rabbitmq.returns",
                            "exchange", returned.getExchange(),
                            "routingKey", returned.getRoutingKey()).increment();
                }
            });
        };
    }
}
