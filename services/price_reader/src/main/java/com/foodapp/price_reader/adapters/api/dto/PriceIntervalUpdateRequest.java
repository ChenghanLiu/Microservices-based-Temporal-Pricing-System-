package com.foodapp.price_reader.adapters.api.dto;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;

/** Omitted values preserve the stored values. Clearing an interval end is not supported here. */
public record PriceIntervalUpdateRequest(
        @Min(0) Integer effectivePriceCent,
        @Pattern(regexp = "[A-Z]{3}") String currency,
        String endAtUtc,
        JsonNode priceComponent,
        JsonNode provenance) {}
