package com.foodapp.price_reader.domain.service;

import com.foodapp.price_reader.adapters.api.dto.PriceIntervalUpdateRequest;
import com.foodapp.price_reader.cache.RedisCacheConfig;
import com.foodapp.price_reader.domain.models.PriceInterval;
import com.foodapp.price_reader.domain.models.PriceKey;
import com.foodapp.price_reader.mapper.PriceIntervalMapper;
import com.foodapp.price_reader.persistence.repository.jpa.JpaPriceSnapshotIntervalRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminRestfulService {
    private final JpaPriceSnapshotIntervalRepository intervalRepo;
    private final PriceIntervalMapper mapper;
    private final PriceQueryService priceQuery;
    private final TimelineService timeline;

    @Transactional
    @CacheEvict(cacheNames = {RedisCacheConfig.PRICE_CACHE, RedisCacheConfig.TIMELINE_CACHE}, allEntries = true)
    public List<PriceInterval> saveBatchPrices(List<PriceInterval> intervals) {
        if (intervals == null || intervals.isEmpty() || intervals.size() > 100) {
            throw new IllegalArgumentException("Batch must contain 1 to 100 intervals");
        }
        return intervalRepo.saveAll(intervals.stream().map(mapper::toEntity).toList())
                .stream().map(mapper::toDomain).toList();
    }
    public Optional<PriceInterval> findById(String id) { return intervalRepo.findById(id).map(mapper::toDomain); }
    public List<PriceInterval> findAll() { return intervalRepo.findAll().stream().map(mapper::toDomain).toList(); }
    public Optional<PriceInterval> findPrice(String skuId, Instant at) { return priceQuery.getPrice(skuId, at); }
    public Optional<PriceInterval> findPrice(PriceKey key, Instant at) { return priceQuery.getPrice(key, at); }
    public List<PriceInterval> getTimeline(PriceKey key, Instant from, Instant to, int limit) {
        return timeline.getTimeline(key, from, to, limit);
    }
    @Transactional
    @CacheEvict(cacheNames = {RedisCacheConfig.PRICE_CACHE, RedisCacheConfig.TIMELINE_CACHE}, allEntries = true)
    public void deleteBySkuId(String skuId) { intervalRepo.deleteBySkuId(skuId); }

    @Transactional
    @CacheEvict(cacheNames = {RedisCacheConfig.PRICE_CACHE, RedisCacheConfig.TIMELINE_CACHE}, allEntries = true)
    public void updateInterval(String id, PriceIntervalUpdateRequest dto) {
        PriceInterval old = intervalRepo.findById(id).map(mapper::toDomain)
                .orElseThrow(() -> new NoSuchElementException("Price interval not found"));
        PriceInterval updated = new PriceInterval(old.intervalId(), old.key(), old.startAtUtc(),
                dto.endAtUtc() == null ? old.endAtUtc() : Instant.parse(dto.endAtUtc()),
                dto.effectivePriceCent() == null ? old.effectivePriceCent() : dto.effectivePriceCent(),
                dto.currency() == null ? old.currency() : dto.currency(),
                dto.priceComponent() == null ? old.priceComponent() : dto.priceComponent(),
                dto.provenance() == null ? old.provenance() : dto.provenance(), old.calcHash());
        intervalRepo.save(mapper.toEntity(updated));
    }
    public List<PriceInterval> getPriceHistory(String skuId) {
        return intervalRepo.findBySkuIdOrderByStartAtUtcAsc(skuId).stream().map(mapper::toDomain).toList();
    }
    public List<PriceInterval> getPricesInRange(int minPrice, int maxPrice) {
        if (minPrice < 0 || maxPrice < minPrice) throw new IllegalArgumentException("Invalid price range");
        return intervalRepo.findByEffectivePriceCentsBetween(minPrice, maxPrice).stream().map(mapper::toDomain).toList();
    }
}
