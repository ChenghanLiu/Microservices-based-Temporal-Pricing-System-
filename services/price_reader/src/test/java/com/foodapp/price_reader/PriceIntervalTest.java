package com.foodapp.price_reader;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.foodapp.price_reader.domain.models.PriceInterval;
import com.foodapp.price_reader.domain.models.PriceKey;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import static org.junit.jupiter.api.Assertions.*;

class PriceIntervalTest {
    private final ObjectMapper json = new ObjectMapper().findAndRegisterModules();
    private final Instant start = Instant.parse("2026-01-01T00:00:00Z");
    private PriceInterval interval(Instant end, int price, String component) throws Exception {
        return new PriceInterval("id", new PriceKey("tenant", "store", "sku", null, null),
                start, end, price, "CAD", json.readTree(component), null, null);
    }
    @Test void intervalsAreHalfOpenAndSupportFreePromotions() throws Exception {
        PriceInterval interval = interval(start.plusSeconds(60), 0, "{\"regularPrice\":100,\"taxRate\":0.13}");
        assertTrue(interval.covers(start));
        assertFalse(interval.covers(start.plusSeconds(60)));
        assertFalse(interval.overlaps(start.plusSeconds(60), start.plusSeconds(120)));
    }
    @Test void rejectsInvalidMoneyAndIntervals() {
        assertThrows(IllegalArgumentException.class, () -> interval(start, 10, "{\"regularPrice\":100,\"taxRate\":0}"));
        assertThrows(IllegalArgumentException.class, () -> interval(null, 101, "{\"regularPrice\":100,\"taxRate\":0}"));
        assertThrows(IllegalArgumentException.class, () -> interval(null, 10, "{\"regularPrice\":100,\"taxRate\":-0.1}"));
        assertThrows(IllegalArgumentException.class, () -> interval(null, 10, "{\"regularPrice\":100.5,\"taxRate\":0}"));
    }
    @Test void serializesToFiniteJsonAndRoundTripsWithoutDerivedProperties() throws Exception {
        PriceInterval interval = interval(null, 90, "{\"regularPrice\":100,\"taxRate\":0}");
        String encoded = json.writeValueAsString(interval);
        assertFalse(encoded.contains("openEnded"));
        assertTrue(encoded.length() < 1000);
        assertEquals(interval, json.readValue(encoded, PriceInterval.class));
    }
}
