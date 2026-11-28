package com.foodapp.snapshot_writer.application;

import com.foodapp.snapshot_writer.message.dto.PriceSnapshotIntervalUpsertedEvent;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties="spring.kafka.listener.auto-startup=false")
@Testcontainers(disabledWithoutDocker=true)
class SnapshotProjectionIntegrationTest {
    @Container static MySQLContainer<?> mysql=new MySQLContainer<>("mysql:8.4");
    @DynamicPropertySource static void database(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url",mysql::getJdbcUrl);r.add("spring.datasource.username",mysql::getUsername);r.add("spring.datasource.password",mysql::getPassword);
    }
    @Autowired SnapshotIntervalUpsertUseCase service;
    @Autowired JdbcTemplate jdbc;
    @Autowired org.springframework.transaction.PlatformTransactionManager transactions;
    @BeforeEach void clear() { jdbc.update("DELETE FROM price_snapshot_interval");jdbc.update("DELETE FROM writer_aggregate_progress");jdbc.update("DELETE FROM writer_price_key_lock"); }
    PriceSnapshotIntervalUpsertedEvent event(String source,String date,int cents,long version) {
        return new PriceSnapshotIntervalUpsertedEvent(UUID.nameUUIDFromBytes(date.getBytes()).toString(),"1","10","100","0","1",Instant.parse(date),null,cents,"CAD",Map.of("regularPrice",cents,"taxRate",0),source,version);
    }
    @Test void splitsHistoryAndHandlesOutOfOrderDatesWithoutOverlap() {
        service.handle(event("request:1","2026-01-01T00:00:00Z",999,1));
        service.handle(event("request:3","2026-01-03T00:00:00Z",1299,1));
        service.handle(event("request:2","2026-01-02T00:00:00Z",1099,1));
        var rows=jdbc.queryForList("SELECT effective_price_cents,end_at_utc FROM price_snapshot_interval ORDER BY start_at_utc");
        assertEquals(3,rows.size());assertEquals(999,rows.get(0).get("effective_price_cents"));assertEquals(1099,rows.get(1).get("effective_price_cents"));assertNull(rows.get(2).get("end_at_utc"));
        assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM price_snapshot_interval a JOIN price_snapshot_interval b ON a.start_at_utc<b.start_at_utc AND (a.end_at_utc IS NULL OR a.end_at_utc>b.start_at_utc)",Integer.class));
    }
    @Test void differentApprovedRequestsWithSameVersionBothApply() {
        assertTrue(service.handle(event("base-price-request:1","2026-01-01T00:00:00Z",999,1)));
        assertTrue(service.handle(event("base-price-request:2","2026-01-02T00:00:00Z",1099,1)));
        assertEquals(2,jdbc.queryForObject("SELECT count(*) FROM price_snapshot_interval",Integer.class));
        assertEquals(1099,jdbc.queryForObject("SELECT effective_price_cents FROM price_snapshot_interval WHERE end_at_utc IS NULL",Integer.class));
    }
    @Test void rollbackRestoresProgressSoDeliveryCanBeRetried() {
        var event = event("request:1","2026-01-01T00:00:00Z",999,1);
        assertThrows(IllegalStateException.class, () -> new org.springframework.transaction.support.TransactionTemplate(transactions).execute(status -> {
            service.handle(event);
            throw new IllegalStateException("failure before commit");
        }));
        assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM writer_aggregate_progress",Integer.class));
        assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM price_snapshot_interval",Integer.class));
        assertTrue(service.handle(event));
    }
    @Test void duplicateAndStaleEventsCannotOverwriteNewerVersion() {
        assertTrue(service.handle(event("request:1","2026-01-01T00:00:00Z",999,2)));
        assertFalse(service.handle(event("request:1","2026-01-01T00:00:00Z",100,1)));
        assertFalse(service.handle(event("request:1","2026-01-01T00:00:00Z",100,2)));
        assertEquals(999,jdbc.queryForObject("SELECT effective_price_cents FROM price_snapshot_interval",Integer.class));
    }
}
