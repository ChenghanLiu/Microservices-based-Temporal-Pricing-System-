package com.foodapp.price_reader;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.foodapp.price_reader.adapters.api.dto.PriceIntervalUpdateRequest;
import com.foodapp.price_reader.cache.RedisCacheConfig;
import com.foodapp.price_reader.domain.models.*;
import com.foodapp.price_reader.domain.service.*;
import com.foodapp.price_reader.persistence.repository.jpa.JpaPriceSnapshotIntervalRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.CacheManager;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import java.time.Instant;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

@Testcontainers(disabledWithoutDocker = true)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(properties = {
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.flyway.enabled=false",
        "grpc.server.port=-1", "jwt.secret=test-only-reader-secret-at-least-thirty-two-bytes",
        "app.bootstrap.enabled=false"})
class PriceReaderIntegrationTest {
    @Container static final MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.4");
    @Container static final GenericContainer<?> redis = new GenericContainer<>("redis:7.4-alpine").withExposedPorts(6379);
    @DynamicPropertySource static void configure(DynamicPropertyRegistry props) {
        props.add("spring.datasource.url", mysql::getJdbcUrl);
        props.add("spring.datasource.username", mysql::getUsername);
        props.add("spring.datasource.password", mysql::getPassword);
        props.add("spring.data.redis.host", redis::getHost);
        props.add("spring.data.redis.port", () -> redis.getMappedPort(6379));
    }
    @Autowired AdminRestfulService admin;
    @Autowired PriceQueryService query;
    @Autowired TimelineService timeline;
    @Autowired JpaPriceSnapshotIntervalRepository repo;
    @Autowired CacheManager caches;
    @Autowired ObjectMapper json;
    private final Instant start = Instant.parse("2026-01-01T00:00:00Z");
    @BeforeEach void reset() {
        repo.deleteAll();
        caches.getCache(RedisCacheConfig.PRICE_CACHE).clear();
        caches.getCache(RedisCacheConfig.TIMELINE_CACHE).clear();
    }
    private PriceInterval interval(String id, String sku, String segment, Instant from, Instant to, int cents) throws Exception {
        return new PriceInterval(id, new PriceKey("tenant", "store", sku, segment, "web"), from, to,
                cents, "CAD", json.readTree("{\"regularPrice\":1000,\"taxRate\":0.13}"), null, null);
    }
    @Test void cachesPriceAndTimelineRoundTripsAndInvalidatesAfterCommittedUpdates() throws Exception {
        var price = interval("one", "sku", null, start, null, 900);
        admin.saveBatchPrices(List.of(price));
        assertEquals(price, query.getPrice("sku", start).orElseThrow());
        assertEquals(price, query.getPrice("sku", start).orElseThrow()); // actual Redis cache read
        assertEquals(List.of(price), timeline.getTimeline(price.key(), start, start.plusSeconds(60), 100));
        assertEquals(List.of(price), timeline.getTimeline(price.key(), start, start.plusSeconds(60), 100));
        admin.updateInterval("one", new PriceIntervalUpdateRequest(800, null, null, null, null));
        assertEquals(800, query.getPrice("sku", start).orElseThrow().effectivePriceCent());
        assertEquals(800, timeline.getTimeline(price.key(), start, start.plusSeconds(60), 100).getFirst().effectivePriceCent());
    }
    @Test void queriesHalfOpenHistoryAndKeepsSegmentsSeparate() throws Exception {
        var first = interval("first", "sku", null, start, start.plusSeconds(60), 900);
        var second = interval("second", "sku", null, start.plusSeconds(60), null, 800);
        var vip = interval("vip", "sku", "vip", start, null, 700);
        admin.saveBatchPrices(List.of(first, second, vip));
        assertEquals(List.of(second), timeline.getTimeline(first.key(), start.plusSeconds(60), start.plusSeconds(120), 100));
        assertEquals(List.of(vip), timeline.getTimeline(vip.key(), start, start.plusSeconds(120), 100));
        assertEquals(3, admin.getPriceHistory("sku").size());
        assertEquals(vip, query.getPrice(vip.key(), start).orElseThrow());
        assertEquals(first, query.getPrice(first.key(), start).orElseThrow());
    }
    @Test void duplicateNaturalKeyRollsBackTheWholeBatch() throws Exception {
        var first = interval("first", "sku", null, start, null, 900);
        var duplicate = interval("second", "sku", null, start, null, 800);
        assertThrows(RuntimeException.class, () -> admin.saveBatchPrices(List.of(first, duplicate)));
        assertEquals(0, repo.count());
    }
}
