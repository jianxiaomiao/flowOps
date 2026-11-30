package com.example.demo.messaging;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.QueueInformation;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "flowops.messaging", name = "enabled", havingValue = "true")
/**
 * 死信队列（DLQ）观测与受控重放服务。
 *
 * <p>当消息因消费异常重试耗尽进入 {@link RabbitTopology#DEAD_LETTER_QUEUE} 后，
 * 可通过本服务查询积压数量，并在故障排查修复后按批量上限重放回主交换机。</p>
 */
public class DeadLetterReplayService {
    private final AmqpAdmin amqpAdmin;
    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;

    /**
     * 查询当前死信队列中的消息积压数量。
     *
     * @return 死信队列消息数；若队列尚未声明则返回 0。
     */
    public int getDeadLetterCount() {
        QueueInformation info = amqpAdmin.getQueueInfo(RabbitTopology.DEAD_LETTER_QUEUE);
        return info == null ? 0 : info.getMessageCount();
    }

    /**
     * 从死信队列拉取最多 {@code maxMessages} 条消息并重放回 {@link RabbitTopology#EXCHANGE}。
     *
     * <p>优先使用 RabbitMQ 死信头 {@code x-first-death-queue} / {@code x-death} 还原路由键，
     * 缺失时从 JSON 信封的 {@code eventType} 推导路由键。</p>
     *
     * @param maxMessages 本次最多重放的消息条数。
     * @return 实际成功重放并收到 Broker ACK 的消息条数。
     */
    public int replay(int maxMessages) {
        int replayed = 0;
        for (int i = 0; i < maxMessages; i++) {
            Message message = rabbitTemplate.receive(RabbitTopology.DEAD_LETTER_QUEUE, 500);
            if (message == null) {
                break;
            }
            String body = new String(message.getBody(), StandardCharsets.UTF_8);
            String routingKey = resolveRoutingKey(message, body);
            CorrelationData correlation = new CorrelationData("dlq-replay-" + System.nanoTime());
            try {
                rabbitTemplate.convertAndSend(RabbitTopology.EXCHANGE, routingKey, body, correlation);
                CorrelationData.Confirm confirm = correlation.getFuture().get(5, TimeUnit.SECONDS);
                if (!confirm.isAck() || correlation.getReturned() != null) {
                    throw new IllegalStateException("Replay rejected or unroutable: routingKey=" + routingKey);
                }
                replayed++;
                log.info("DLQ 消息重放成功 routingKey={} replayedCount={}", routingKey, replayed);
            } catch (Exception ex) {
                // 重放失败时把消息放回 DLQ，避免人工补偿过程中二次丢消息
                rabbitTemplate.send(RabbitTopology.DEAD_LETTER_EXCHANGE, RabbitTopology.DEAD_LETTER_ROUTING_KEY, message);
                log.error("DLQ 消息重放失败并已退回 DLQ routingKey={}", routingKey, ex);
                break;
            }
        }
        return replayed;
    }

    private String resolveRoutingKey(Message message, String body) {
        Object firstDeathQueue = message.getMessageProperties().getHeaders().get("x-first-death-queue");
        if (RabbitTopology.KNOWLEDGE_QUEUE.equals(String.valueOf(firstDeathQueue))) {
            return "knowledge.article.replayed";
        }
        try {
            JsonNode root = objectMapper.readTree(body);
            String eventType = root.path("eventType").asText("");
            if (!eventType.isBlank()) {
                return eventType.toLowerCase(Locale.ROOT).replace('_', '.');
            }
        } catch (Exception ignored) {
            // 非 JSON 消息兜底路由到通知队列
        }
        return "ticket.replayed";
    }
}
