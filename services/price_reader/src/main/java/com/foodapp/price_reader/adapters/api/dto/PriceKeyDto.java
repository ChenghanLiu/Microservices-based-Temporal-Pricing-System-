package com.foodapp.price_reader.adapters.api.dto;

import jakarta.validation.constraints.*;

//record is similar to NoArgsConstructor
public record PriceKeyDto(
    @NotBlank @Size(max = 64) String tenantId,
    @NotBlank @Size(max = 64) String storeId,
    @NotBlank @Size(max = 128) String skuId,
    String userSegId,
    String channelId
){}
