package com.foodapp.base_price_manager.infrastructure.messaging;

import com.foodapp.base_price_manager.infrastructure.persistence.repository.PriceOutboxRepository;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PriceOutboxPublisherTest {
    PriceOutboxRepository repository=mock(PriceOutboxRepository.class);
    @SuppressWarnings("unchecked") KafkaTemplate<String,String> kafka=mock(KafkaTemplate.class);
    PriceOutboxPublisher publisher=new PriceOutboxPublisher(repository,kafka,"prices");
    @Test void brokerFailureLeavesEventPending() {
        when(repository.lockPending()).thenReturn(List.of(new PriceOutboxRepository.Pending(1,"key","payload")));
        when(kafka.send("prices","key","payload")).thenReturn(CompletableFuture.failedFuture(new IllegalStateException("broker unavailable")));
        assertThrows(IllegalStateException.class,publisher::publish);
        verify(repository,never()).markPublished(anyLong());
    }
    @Test void marksPublishedOnlyAfterBrokerAcknowledgement() {
        when(repository.lockPending()).thenReturn(List.of(new PriceOutboxRepository.Pending(1,"key","payload")));
        when(kafka.send("prices","key","payload")).thenReturn(CompletableFuture.completedFuture(null));
        publisher.publish();
        var order=inOrder(kafka,repository);order.verify(repository).lockPending();order.verify(kafka).send("prices","key","payload");order.verify(repository).markPublished(1);
    }
}
