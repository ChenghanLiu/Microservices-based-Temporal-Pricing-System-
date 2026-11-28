package com.foodapp.price_reader.adapters.api.dto;

import com.fasterxml.jackson.databind.JsonNode;
import com.foodapp.price_reader.domain.models.PriceKey;

import java.time.Instant;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

public record PriceIntervalDto(
        // In dto, startAtUtc and endAtUtc are converted to String to allow better understanding across diff language
        @NotBlank @Size(max = 36) String intervalId,
        @NotNull @Valid PriceKeyDto key,
        @NotBlank String startAtUtc, //ISO-8601 string
        String endAtUtc, // nullable
        @Min(0) int effectivePriceCent,
        @NotBlank @Pattern(regexp = "[A-Z]{3}") String currency,
        @NotNull JsonNode priceComponent,
        JsonNode provenance,
        String calcHash // nullable
) {


}
