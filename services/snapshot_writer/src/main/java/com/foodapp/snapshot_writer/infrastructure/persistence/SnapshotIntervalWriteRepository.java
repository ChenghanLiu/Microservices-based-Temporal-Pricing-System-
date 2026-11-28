package com.foodapp.snapshot_writer.infrastructure.persistence;
import com.foodapp.snapshot_writer.message.dto.PriceSnapshotIntervalUpsertedEvent;
public interface SnapshotIntervalWriteRepository {
    void lockPriceKey(String key);
    boolean claimVersion(String aggregateId, long version);
    void upsert(PriceSnapshotIntervalUpsertedEvent event);
}
