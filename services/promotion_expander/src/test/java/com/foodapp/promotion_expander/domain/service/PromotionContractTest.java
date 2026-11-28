package com.foodapp.promotion_expander.domain.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.foodapp.promotion_expander.domain.model.PromotionRules;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class PromotionContractTest {
    private final ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());

    @Test
    void producerAnnualRecurrenceListsAreExpandedAndRoundTrip() throws Exception {
        PromotionRules rules = mapper.readValue("""
            {"schedule_rules":{"timezone":"UTC","recurrence":{"type":"ANNUALLY",
              "months_of_year":[1,12],"days_of_month":[2,20]},
              "intraday_windows":[{"start_time":"10:00:00","end_time":"12:00:00"}]},
             "effect":{"type":"PERCENTAGE_OFF_ORDER","value":10},
             "stacking_rules":{"priority":1,"behavior":"EXCLUSIVE"}}
            """, PromotionRules.class);
        var reloaded = mapper.readValue(mapper.writeValueAsString(rules), PromotionRules.class);
        var result = new SlicingEngine().expand(reloaded, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31),
                Instant.parse("2026-12-01T00:00:00Z"), Instant.parse("2027-01-01T00:00:00Z"));
        assertThat(result).extracting(slice -> slice.getDate()).containsExactly(LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 20));
    }
}
