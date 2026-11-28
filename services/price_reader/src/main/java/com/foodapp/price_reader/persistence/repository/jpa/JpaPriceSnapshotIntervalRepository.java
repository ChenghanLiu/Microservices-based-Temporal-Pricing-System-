package com.foodapp.price_reader.persistence.repository.jpa;

import com.foodapp.price_reader.persistence.entity.PriceSnapshotIntervalEntity;
import jakarta.transaction.Transactional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface JpaPriceSnapshotIntervalRepository extends JpaRepository<PriceSnapshotIntervalEntity, String> {

    /**
     * Find a price snapshot that is valid for a specific SKU ID and instant.
     */
    @Query("SELECT ps FROM PriceSnapshotIntervalEntity ps " +
            "WHERE ps.skuId = :skuId " +
            "AND ps.startAtUtc <= :atInstant " +
            "AND (ps.endAtUtc > :atInstant OR ps.endAtUtc IS NULL)")
    Optional<PriceSnapshotIntervalEntity> findByValidPriceForInstant(
            @Param("skuId") String skuId,
            @Param("atInstant") Instant atInstant
    );

    @Query("SELECT ps FROM PriceSnapshotIntervalEntity ps " +
            "WHERE ps.skuId IN :skuIds " + //USE IN clause
            "AND ps.startAtUtc <= :atInstant " +
            "AND (ps.endAtUtc > :atInstant OR ps.endAtUtc IS NULL)")
    List<PriceSnapshotIntervalEntity> findByValidPriceListForInstant(
            @Param("skuIds") List<String> skuIds,
            @Param("atInstant") Instant atInstant
    );

    /**
     * Find overlapping price snapshots based on multiple attributes of the PriceKey.
     */
    @Query("SELECT ps FROM PriceSnapshotIntervalEntity ps " +
            "WHERE ps.tenantId = :tenantId " +
            "AND ps.storeId = :storeId " +
            "AND ps.skuId = :skuId " +
            "AND ((:userSegId IS NULL AND ps.userSegId IS NULL) OR ps.userSegId = :userSegId) " +
            "AND ((:channelId IS NULL AND ps.channelId IS NULL) OR ps.channelId = :channelId) " +
            "AND ps.startAtUtc < :to " +
            "AND (ps.endAtUtc > :from OR ps.endAtUtc IS NULL) " +
            "ORDER BY ps.startAtUtc ASC")
    List<PriceSnapshotIntervalEntity> findOverlapping(
            @Param("tenantId") String tenantId,
            @Param("storeId") String storeId,
            @Param("skuId") String skuId,
            @Param("userSegId") String userSegId,
            @Param("channelId") String channelId,
            @Param("from") Instant from,
            @Param("to") Instant to,
            Pageable pageable
    );
    @Query("""
            SELECT ps FROM PriceSnapshotIntervalEntity ps
            WHERE ps.tenantId = :tenantId AND ps.storeId = :storeId AND ps.skuId = :skuId
            AND ps.userSegId = :userSegId AND ps.channelId = :channelId
            AND ps.startAtUtc <= :at AND (ps.endAtUtc > :at OR ps.endAtUtc IS NULL)
            """)
    Optional<PriceSnapshotIntervalEntity> findScopedPrice(
            @Param("tenantId") String tenantId, @Param("storeId") String storeId,
            @Param("skuId") String skuId, @Param("userSegId") String userSegId,
            @Param("channelId") String channelId, @Param("at") Instant at);

    void deleteBySkuId(String skuid);

    @Modifying
    @Transactional
    @Query("""
        UPDATE PriceSnapshotIntervalEntity p
        set
            p.effectivePriceCents=COALESCE(:price, p.effectivePriceCents),
            p.currency= COALESCE(:currency, p.currency),
            p.endAtUtc= COALESCE(:endAtUtc, p.endAtUtc),
            p.priceComponentJson=COALESCE(:priceComponentJson, p.priceComponentJson),
            p.provenanceJson =COALESCE(:provenanceJson, p.provenanceJson)
        WHERE p.intervalId = :intervalId
        """)
    int updateDynamicFields(
            @Param("intervalId") String intervalId,
            @Param("price") Integer price,
            @Param("currency") String currency,
            @Param("endAtUtc") Instant endAtUtc,
            @Param("priceComponentJson") String priceComponentJson,
            @Param("provenanceJson") String provenanceJson
    );

    List<PriceSnapshotIntervalEntity> findBySkuIdOrderByStartAtUtcAsc(String skuId);
    List<PriceSnapshotIntervalEntity> findByEffectivePriceCentsBetween(int minPrice, int maxPrice);



}