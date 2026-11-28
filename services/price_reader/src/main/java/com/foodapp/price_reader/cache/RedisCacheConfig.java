package com.foodapp.price_reader.cache;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.foodapp.price_reader.domain.models.PriceInterval;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.Jackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import java.time.Duration;
import java.util.List;
import java.util.Map;

@Configuration
@EnableCaching
@ConditionalOnProperty(name = "spring.cache.type", havingValue = "redis", matchIfMissing = true)
public class RedisCacheConfig {
    public static final String PRICE_CACHE = "price_cache";
    public static final String TIMELINE_CACHE = "timelineCache";

    @Bean
    public RedisCacheManager redisCacheManager(RedisConnectionFactory connectionFactory, ObjectMapper mapper,
            @Value("${app.cache.redis.keyPrefix:reader}") String prefix,
            @Value("${app.cache.price.ttl:PT5M}") Duration priceTtl,
            @Value("${app.cache.timeline.ttl:PT5M}") Duration timelineTtl) {
        var base = RedisCacheConfiguration.defaultCacheConfig().disableCachingNullValues()
                .prefixCacheNameWith(prefix + "::");
        var priceSerializer = new Jackson2JsonRedisSerializer<>(mapper, PriceInterval.class);
        var timelineSerializer = new Jackson2JsonRedisSerializer<List<PriceInterval>>(mapper,
                mapper.getTypeFactory().constructCollectionType(List.class, PriceInterval.class));
        return RedisCacheManager.builder(connectionFactory).cacheDefaults(base)
                .withInitialCacheConfigurations(Map.of(
                    PRICE_CACHE, base.entryTtl(priceTtl).serializeValuesWith(
                        RedisSerializationContext.SerializationPair.fromSerializer(priceSerializer)),
                    TIMELINE_CACHE, base.entryTtl(timelineTtl).serializeValuesWith(
                        RedisSerializationContext.SerializationPair.fromSerializer(timelineSerializer))))
                .transactionAware().build();
    }
}
