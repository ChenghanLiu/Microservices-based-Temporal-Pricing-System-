package com.foodapp.snapshot_writer.infrastructure.persistence;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foodapp.snapshot_writer.message.dto.PriceSnapshotIntervalUpsertedEvent;
import java.sql.Timestamp;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcSnapshotIntervalWriteRepository implements SnapshotIntervalWriteRepository {
    private static final String KEY = "tenant_id=? AND store_id=? AND sku_id=? AND user_seg_id=? AND channel_id=?";
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    public JdbcSnapshotIntervalWriteRepository(JdbcTemplate jdbc, ObjectMapper mapper) { this.jdbc=jdbc; this.mapper=mapper; }
    public void lockPriceKey(String key) {
        jdbc.update("INSERT INTO writer_price_key_lock(price_key) VALUES (?) ON DUPLICATE KEY UPDATE lock_value=lock_value",key);
    }
    public boolean claimVersion(String aggregateId, long version) {
        jdbc.update("INSERT IGNORE INTO writer_aggregate_progress(source_aggregate_id,last_version) VALUES (?,-1)",aggregateId);
        return jdbc.update("UPDATE writer_aggregate_progress SET last_version=? WHERE source_aggregate_id=? AND last_version<?", version,aggregateId,version)>0;
    }
    public void upsert(PriceSnapshotIntervalUpsertedEvent e) {
        var start=Timestamp.from(e.startAtUtc());
        var args = new Object[]{e.tenantId(),e.storeId(),e.skuId(),e.segment(),e.channel(),start};
        var next=jdbc.query("SELECT start_at_utc FROM price_snapshot_interval WHERE "+KEY+" AND start_at_utc>? ORDER BY start_at_utc LIMIT 1", (rs,n)->rs.getTimestamp(1).toInstant(),args);
        var end=e.endAtUtc();
        if (!next.isEmpty() && (end==null || next.getFirst().isBefore(end))) end=next.getFirst();
        jdbc.update("UPDATE price_snapshot_interval SET end_at_utc=? WHERE "+KEY+" AND start_at_utc<? AND (end_at_utc IS NULL OR end_at_utc>?)",
            start,e.tenantId(),e.storeId(),e.skuId(),e.segment(),e.channel(),start,start);
        try {
            jdbc.update("INSERT INTO price_snapshot_interval(interval_id,tenant_id,store_id,sku_id,user_seg_id,channel_id,start_at_utc,end_at_utc,effective_price_cents,currency,price_components,provenance) VALUES (?,?,?,?,?,?,?,?,?,?,?,?) ON DUPLICATE KEY UPDATE end_at_utc=VALUES(end_at_utc),effective_price_cents=VALUES(effective_price_cents),currency=VALUES(currency),price_components=VALUES(price_components),provenance=VALUES(provenance)",
                UUID.nameUUIDFromBytes((e.priceKey()+":"+e.startAtUtc()).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString(),e.tenantId(),e.storeId(),e.skuId(),e.segment(),e.channel(),start,end==null?null:Timestamp.from(end),e.effectivePriceCents(),e.currency(),mapper.writeValueAsString(e.priceComponents()),mapper.writeValueAsString(Map.of("sourceAggregateId",e.sourceAggregateId(),"sourceAggregateVersion",e.sourceAggregateVersion())));
        } catch (JsonProcessingException ex) { throw new IllegalArgumentException("Invalid price components",ex); }
    }
}
