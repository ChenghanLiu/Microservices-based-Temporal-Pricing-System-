package com.foodapp.snapshot_writer.message.dto;

import java.time.Instant;
import java.util.Map;

public record PriceSnapshotIntervalUpsertedEvent(String intervalId, String tenantId, String storeId, String skuId,
    String userSegId, String channelId, Instant startAtUtc, Instant endAtUtc, int effectivePriceCents,
    String currency, Map<String,Object> priceComponents, String sourceAggregateId, long sourceAggregateVersion) {
    public String priceKey() {
        var canonical = new StringBuilder();
        for (String part : new String[]{tenantId,storeId,skuId,segment(),channel()}) canonical.append(part.length()).append(':').append(part);
        try {
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                .digest(canonical.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    public String segment() { return userSegId == null ? "" : userSegId; }
    public String channel() { return channelId == null ? "" : channelId; }
    public void validate() {
        java.util.UUID.fromString(intervalId);
        if (tenantId == null || tenantId.isBlank() || tenantId.length()>64 || storeId == null || storeId.isBlank() || storeId.length()>64
            || skuId == null || skuId.isBlank() || skuId.length()>128 || segment().length()>64 || channel().length()>64
            || sourceAggregateId == null || sourceAggregateId.isBlank() || sourceAggregateId.length()>128)
            throw new IllegalArgumentException("Valid price key and source aggregate are required");
        if (startAtUtc == null || (endAtUtc != null && !endAtUtc.isAfter(startAtUtc))) throw new IllegalArgumentException("Invalid interval");
        if (effectivePriceCents < 0 || sourceAggregateVersion < 0) throw new IllegalArgumentException("Price and version must be nonnegative");
        if (currency == null || !currency.matches("[A-Z]{3}") || priceComponents == null) throw new IllegalArgumentException("Currency and priceComponents are required");
        Object regularPrice = priceComponents.get("regularPrice");
        Object taxRate = priceComponents.get("taxRate");
        if (!(regularPrice instanceof Integer || regularPrice instanceof Long || regularPrice instanceof java.math.BigInteger)
            || !(taxRate instanceof Number)) throw new IllegalArgumentException("regularPrice must be integer cents and taxRate must be numeric");
        try {
            int regularCents = new java.math.BigDecimal(regularPrice.toString()).intValueExact();
            if (regularCents < effectivePriceCents || new java.math.BigDecimal(taxRate.toString()).signum() < 0)
                throw new IllegalArgumentException("Invalid regular price or tax rate");
        } catch (ArithmeticException | NumberFormatException e) { throw new IllegalArgumentException("Invalid price components", e); }
    }
}
