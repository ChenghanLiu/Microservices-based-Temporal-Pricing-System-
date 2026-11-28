package com.foodapp.snapshot_writer.application;

import com.foodapp.snapshot_writer.infrastructure.persistence.SnapshotIntervalWriteRepository;
import com.foodapp.snapshot_writer.message.dto.PriceSnapshotIntervalUpsertedEvent;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SnapshotIntervalUpsertUseCase {
    private final SnapshotIntervalWriteRepository repository;
    public SnapshotIntervalUpsertUseCase(SnapshotIntervalWriteRepository repository) { this.repository=repository; }
    @Transactional
    public boolean handle(PriceSnapshotIntervalUpsertedEvent event) {
        event.validate();
        repository.lockPriceKey(event.priceKey());
        if (!repository.claimVersion(event.sourceAggregateId(),event.sourceAggregateVersion())) return false;
        repository.upsert(event);
        return true;
    }
}
