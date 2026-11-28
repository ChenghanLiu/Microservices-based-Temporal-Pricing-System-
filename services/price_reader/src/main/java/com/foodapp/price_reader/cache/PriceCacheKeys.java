package com.foodapp.price_reader.cache;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import java.util.Base64;

@Component("priceCacheKeys")
public class PriceCacheKeys {
    private final ObjectMapper mapper;
    public PriceCacheKeys(ObjectMapper mapper) { this.mapper = mapper; }
    // Encode the complete tuple, including segment, channel and nanosecond precision.
    public String key(Object... parts) {
        try { return Base64.getUrlEncoder().withoutPadding().encodeToString(mapper.writeValueAsBytes(parts)); }
        catch (JsonProcessingException ex) { throw new IllegalArgumentException("Invalid cache key", ex); }
    }
}
