package com.foodapp.snapshot_writer.message;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.foodapp.snapshot_writer.application.SnapshotIntervalUpsertUseCase;
import com.foodapp.snapshot_writer.infrastructure.cache.PriceCacheInvalidator;
import com.foodapp.snapshot_writer.message.dto.PriceSnapshotIntervalUpsertedEvent;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.support.Acknowledgment;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

class SnapshotIntervalConsumerTest {
    ObjectMapper mapper=mock(ObjectMapper.class);
    SnapshotIntervalUpsertUseCase useCase=mock(SnapshotIntervalUpsertUseCase.class);
    PriceCacheInvalidator cache=mock(PriceCacheInvalidator.class);
    Acknowledgment ack=mock(Acknowledgment.class);
    SnapshotIntervalConsumer consumer=new SnapshotIntervalConsumer(mapper,useCase,cache);
    ConsumerRecord<String,String> record=new ConsumerRecord<>("prices",0,1,"key","payload");
    @Test void acknowledgesOnlyAfterCommittedWriteAndInvalidation() throws Exception {
        var event=mock(PriceSnapshotIntervalUpsertedEvent.class);
        when(mapper.readValue("payload",PriceSnapshotIntervalUpsertedEvent.class)).thenReturn(event);
        consumer.consume(record,ack);
        var order=inOrder(useCase,cache,ack);
        order.verify(useCase).handle(event);order.verify(cache).invalidate();order.verify(ack).acknowledge();
    }
    @Test void persistenceFailureMustNotAcknowledge() throws Exception {
        var event=mock(PriceSnapshotIntervalUpsertedEvent.class);
        when(mapper.readValue("payload",PriceSnapshotIntervalUpsertedEvent.class)).thenReturn(event);
        when(useCase.handle(event)).thenThrow(new IllegalStateException("db down"));
        assertThrows(IllegalStateException.class,()->consumer.consume(record,ack));
        verifyNoInteractions(cache,ack);
    }
    @Test void redisFailureMustBeRetriedEvenAfterDatabaseCommit() throws Exception {
        doThrow(new IllegalStateException("redis down")).when(cache).invalidate();
        assertThrows(IllegalStateException.class,()->consumer.consume(record,ack));
        verifyNoInteractions(ack);
    }
}
