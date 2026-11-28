package com.foodapp.promotion_service.domain.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.foodapp.promotion_service.domain.mapper.PromotionMapper;
import com.foodapp.promotion_service.domain.model.PromotionChangedEventPayload;
import com.foodapp.promotion_service.domain.model.PromotionOutboxDomain;
import com.foodapp.promotion_service.domain.model.PromotionRules;
import com.foodapp.promotion_service.domain.model.enums.MaskType;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class PromotionJsonContractTest {
    @Test
    void nestedRulesAndPolymorphicRecurrenceRoundTripThroughOutbox() throws Exception {
        var mapper = new ObjectMapper().registerModule(new JavaTimeModule());
        var rules = mapper.readValue("""
                {"schedule_rules":{"timezone":"UTC","recurrence":{"type":"ANNUALLY",
                  "months_of_year":[1,12],"days_of_month":[2,20]},
                  "intraday_windows":[{"start_time":"10:00:00","end_time":"12:00:00"}]},
                 "effect":{"type":"PERCENTAGE_OFF_ORDER","value":10},
                 "stacking_rules":{"priority":1,"behavior":"EXCLUSIVE"}}
                """, PromotionRules.class);
        rules.validate();
        var payload = new PromotionChangedEventPayload(UUID.randomUUID(), UUID.randomUUID(), 4, "PUBLISHED",
                List.of(MaskType.STATUS), OffsetDateTime.parse("2026-12-01T00:00:00Z"),
                OffsetDateTime.parse("2026-12-31T23:00:00Z"), null, rules);
        var original = PromotionOutboxDomain.createOutbox(payload.messageId(), payload.promotionId(), 4,
                List.of("STATUS"), payload);
        var entity = PromotionMapper.toEntity(original);
        var decoded = PromotionMapper.toDomain(entity);
        assertThat(decoded.getPayload()).isEqualTo(payload);
        assertThat(mapper.readTree(entity.getPayload()).get("startDate").asText()).isEqualTo("2026-12-01T00:00:00Z");
        assertThat(mapper.readTree(entity.getPayload()).at("/rules/schedule_rules/recurrence/days_of_month").size()).isEqualTo(2);
    }
}
