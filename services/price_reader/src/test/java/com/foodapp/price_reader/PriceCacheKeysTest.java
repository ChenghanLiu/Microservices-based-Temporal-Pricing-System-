package com.foodapp.price_reader;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foodapp.price_reader.cache.PriceCacheKeys;
import com.foodapp.price_reader.domain.models.PriceKey;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import static org.junit.jupiter.api.Assertions.*;
class PriceCacheKeysTest {
    @Test void separatesSegmentsChannelsNanosecondsAndSeparatorCharacters() {
        var keys = new PriceCacheKeys(new ObjectMapper().findAndRegisterModules());
        Instant at = Instant.parse("2026-01-01T00:00:00Z");
        assertNotEquals(keys.key(new PriceKey("t", "s", "sku", "vip", "web"), at),
                keys.key(new PriceKey("t", "s", "sku", null, "web"), at));
        assertNotEquals(keys.key("sku", at), keys.key("sku", at.plusNanos(1)));
        assertNotEquals(keys.key("a:b", "c"), keys.key("a", "b:c"));
    }
}
