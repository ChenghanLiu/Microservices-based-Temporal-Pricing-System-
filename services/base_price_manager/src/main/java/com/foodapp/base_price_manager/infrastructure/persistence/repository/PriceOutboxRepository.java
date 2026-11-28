package com.foodapp.base_price_manager.infrastructure.persistence.repository;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foodapp.base_price_manager.infrastructure.persistence.entity.BasePriceChangeRequestEntity;
import java.util.*;
import java.nio.charset.StandardCharsets;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class PriceOutboxRepository {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    public PriceOutboxRepository(JdbcTemplate jdbc, ObjectMapper mapper) { this.jdbc=jdbc; this.mapper=mapper; }
    public void enqueue(BasePriceChangeRequestEntity e) {
        var key = e.getTenantId()+":"+e.getStoreId()+":"+e.getSkuId()+":"+e.getUserSegId()+":"+e.getChannelId();
        var payload = new LinkedHashMap<String,Object>();
        payload.put("tenantId", e.getTenantId().toString()); payload.put("storeId", e.getStoreId().toString());
        payload.put("skuId", e.getSkuId().toString()); payload.put("userSegId", e.getUserSegId().toString());
        payload.put("channelId", e.getChannelId().toString()); payload.put("startAtUtc", e.getStartAtUtc());
        payload.put("endAtUtc", null); payload.put("effectivePriceCents", e.getBasePrice().movePointRight(2).intValueExact());
        payload.put("currency", e.getCurrency());
        payload.put("priceComponents", Map.of("regularPrice", e.getBasePrice().movePointRight(2).intValueExact(), "taxRate", 0));
        payload.put("sourceAggregateId", "base-price-request:"+e.getId()); payload.put("sourceAggregateVersion", e.getVersion());
        payload.put("intervalId", UUID.nameUUIDFromBytes((key+":"+e.getStartAtUtc()).getBytes(StandardCharsets.UTF_8)).toString());
        try {
            jdbc.update("INSERT INTO base_price_manager.price_outbox(aggregate_key,payload) VALUES (?,?)", key, mapper.writeValueAsString(payload));
        } catch (JsonProcessingException ex) { throw new IllegalStateException("Cannot serialize price event", ex); }
    }
    public record Pending(long id, String key, String payload) {}
    public List<Pending> lockPending() {
        return jdbc.query("SELECT id,aggregate_key,payload FROM base_price_manager.price_outbox WHERE published_at IS NULL ORDER BY id LIMIT 50 FOR UPDATE SKIP LOCKED",
            (rs,n) -> new Pending(rs.getLong(1),rs.getString(2),rs.getString(3)));
    }
    public void markPublished(long id) { jdbc.update("UPDATE base_price_manager.price_outbox SET published_at=now() WHERE id=?",id); }
}
