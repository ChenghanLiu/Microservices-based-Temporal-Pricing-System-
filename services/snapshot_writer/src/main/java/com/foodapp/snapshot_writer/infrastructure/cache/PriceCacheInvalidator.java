package com.foodapp.snapshot_writer.infrastructure.cache;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
public class PriceCacheInvalidator {
    private final StringRedisTemplate redis;
    private final String prefix;
    public PriceCacheInvalidator(StringRedisTemplate redis, @Value("${app.cache.key-prefix:reader}") String prefix) {
        this.redis=redis;this.prefix=prefix;
    }
    public void invalidate() {
        try (var cursor=redis.scan(ScanOptions.scanOptions().match(prefix+"::*").count(200).build())) {
            while (cursor.hasNext()) redis.delete(cursor.next());
        }
    }
}
