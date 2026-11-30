package com.example.demo.messaging;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.example.demo.entity.OutboxEvent;
import com.example.demo.mapper.OutboxEventMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.core.ReturnedMessage;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class OutboxPublisherTest {

    @BeforeAll
    static void initMybatisPlusTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), OutboxEvent.class);
    }

    @Test
    @SuppressWarnings("unchecked")
    void publishPending_marksFailedWhenMessageIsReturnedUnroutable() {
        OutboxEventMapper mapper = mock(OutboxEventMapper.class);
        RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
        OutboxPublisher publisher = new OutboxPublisher(mapper, rabbitTemplate, new ObjectMapper());

        OutboxEvent event = new OutboxEvent();
        event.setId(1L);
        event.setEventId("evt-unroutable-1");
        event.setTenantId(10L);
        event.setAggregateType("TICKET");
        event.setAggregateId(99L);
        event.setEventType("UNKNOWN_EVENT");
        event.setPayload("{\"ticketNo\":\"T-1\"}");
        event.setStatus("PENDING");
        event.setRetryCount(0);

        when(mapper.selectList(any())).thenReturn(List.of(event));
        doAnswer(invocation -> {
            CorrelationData correlation = invocation.getArgument(3);
            Message returnedMsg = new Message("{}".getBytes(StandardCharsets.UTF_8), new MessageProperties());
            correlation.setReturned(new ReturnedMessage(returnedMsg, 312, "NO_ROUTE", RabbitTopology.EXCHANGE, "unknown.event"));
            correlation.getFuture().complete(new CorrelationData.Confirm(true, null));
            return null;
        }).when(rabbitTemplate).convertAndSend(anyString(), anyString(), anyString(), any(CorrelationData.class));

        publisher.publishPending();

        ArgumentCaptor<LambdaUpdateWrapper<OutboxEvent>> captor = ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(mapper).update(isNull(), captor.capture());
        assertThat(captor.getValue().getParamNameValuePairs().values()).contains("FAILED");
    }

    @Test
    @SuppressWarnings("unchecked")
    void publishPending_marksPublishedWhenAckedAndNotReturned() {
        OutboxEventMapper mapper = mock(OutboxEventMapper.class);
        RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
        OutboxPublisher publisher = new OutboxPublisher(mapper, rabbitTemplate, new ObjectMapper());

        OutboxEvent event = new OutboxEvent();
        event.setId(2L);
        event.setEventId("evt-ok-1");
        event.setTenantId(10L);
        event.setAggregateType("TICKET");
        event.setAggregateId(100L);
        event.setEventType("TICKET_CREATED");
        event.setPayload("{\"ticketNo\":\"T-2\"}");
        event.setStatus("PENDING");

        when(mapper.selectList(any())).thenReturn(List.of(event));
        doAnswer(invocation -> {
            CorrelationData correlation = invocation.getArgument(3);
            correlation.getFuture().complete(new CorrelationData.Confirm(true, null));
            return null;
        }).when(rabbitTemplate).convertAndSend(anyString(), anyString(), anyString(), any(CorrelationData.class));

        publisher.publishPending();

        ArgumentCaptor<LambdaUpdateWrapper<OutboxEvent>> captor = ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(mapper).update(isNull(), captor.capture());
        assertThat(captor.getValue().getParamNameValuePairs().values()).contains("PUBLISHED");
    }
}
