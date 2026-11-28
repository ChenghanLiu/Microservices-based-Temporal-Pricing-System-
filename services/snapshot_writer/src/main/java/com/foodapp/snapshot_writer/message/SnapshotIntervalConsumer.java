package com.foodapp.snapshot_writer.message;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foodapp.snapshot_writer.application.SnapshotIntervalUpsertUseCase;
import com.foodapp.snapshot_writer.infrastructure.cache.PriceCacheInvalidator;
import com.foodapp.snapshot_writer.message.dto.PriceSnapshotIntervalUpsertedEvent;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Service;

@Service
public class SnapshotIntervalConsumer {
    private final ObjectMapper mapper;
    private final SnapshotIntervalUpsertUseCase useCase;
    private final PriceCacheInvalidator cache;
    public SnapshotIntervalConsumer(ObjectMapper mapper, SnapshotIntervalUpsertUseCase useCase, PriceCacheInvalidator cache) {
        this.mapper=mapper;this.useCase=useCase;this.cache=cache;
    }
    @KafkaListener(topics="${app.kafka.topic}", groupId="${app.kafka.groupId}")
    public void consume(ConsumerRecord<String,String> record, Acknowledgment ack) throws JsonProcessingException {
        var event=mapper.readValue(record.value(), PriceSnapshotIntervalUpsertedEvent.class);
        useCase.handle(event); // Return only after the database transaction commits.
        cache.invalidate(); // Also retry this step for duplicate deliveries if Redis was unavailable.
        ack.acknowledge();
    }
}
