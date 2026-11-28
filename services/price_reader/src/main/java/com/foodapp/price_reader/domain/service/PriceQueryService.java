package com.foodapp.price_reader.domain.service;

import com.foodapp.price_reader.cache.RedisCacheConfig;
import com.foodapp.price_reader.domain.models.PriceInterval;
import com.foodapp.price_reader.domain.models.PriceKey;
import com.foodapp.price_reader.mapper.PriceIntervalMapper;
import com.foodapp.price_reader.persistence.entity.PriceSnapshotIntervalEntity;
import com.foodapp.price_reader.persistence.repository.PriceSnapshotIntervalListRepository;
import com.foodapp.price_reader.persistence.repository.jpa.JpaPriceSnapshotIntervalRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PriceQueryService {

    private final JpaPriceSnapshotIntervalRepository repo;
    private final PriceSnapshotIntervalListRepository repoList;

    private final PriceIntervalMapper domainMapper;
    //https://poe.com/s/dKxtsOkluHPXl6jONJI7 following this to implement lookup

    //Avoid transport types (gRPC Timestamp) in the domain/service layer.
    // Express absence explicitly, good fit for returning types where "not found is normal"
    @Cacheable(value = RedisCacheConfig.PRICE_CACHE,
            key = "@priceCacheKeys.key(#skuID, #at)", unless = "#result == null")
    public Optional<PriceInterval> getPrice(String skuID, Instant at) {
        return repo.findByValidPriceForInstant(skuID, at)
                .map(domainMapper::toDomain);
    }

    @Cacheable(value = RedisCacheConfig.PRICE_CACHE,
            key = "@priceCacheKeys.key('scoped', #key, #at)", unless = "#result == null")
    public Optional<PriceInterval> getPrice(PriceKey key, Instant at) {
        return repo.findScopedPrice(key.tenantId(), key.storeId(), key.skuId(),
                key.userSegId(), key.channelId(), at).map(domainMapper::toDomain);
    }

    public Map<String, Optional<PriceInterval>> getPrices(List<String> skuIDs, Instant at) {
        if (skuIDs == null || skuIDs.size() > 100) throw new IllegalArgumentException("At most 100 SKUs are allowed");
        return repoList.getSnapshotPriceList(skuIDs, at);
    }
}
