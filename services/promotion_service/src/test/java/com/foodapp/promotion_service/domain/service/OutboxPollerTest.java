package com.foodapp.promotion_service.domain.service;

import com.foodapp.promotion_service.message.OutboxPoller;
import com.foodapp.promotion_service.persistence.entity.PromotionOutboxEntity;
import com.foodapp.promotion_service.persistence.repository.PromotionOutboxRepository;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class OutboxPollerTest {
    @Test
    void failedKafkaDeliveryStaysPendingAndCanBeRetried() {
        var repository = mock(PromotionOutboxRepository.class);
        KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);
        var poller = new OutboxPoller(repository, kafka);
        ReflectionTestUtils.setField(poller, "topic", "promotion-updates");
        var event = PromotionOutboxEntity.builder().id(UUID.randomUUID())
                .aggregateId(UUID.randomUUID()).payload("{\"promotionVersion\":4}").build();
        when(repository.findPendingBatch(10)).thenReturn(List.of(event));
        when(kafka.send("promotion-updates", event.getAggregateId().toString(), event.getPayload()))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("broker unavailable")))
                .thenReturn(CompletableFuture.completedFuture(mock(SendResult.class)));
        poller.pollAndPublish();
        verify(repository, never()).markAsPublished(any(), any());
        poller.pollAndPublish();
        verify(repository).markAsPublished(eq(event.getId()), any());
    }
}
