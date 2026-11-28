package com.foodapp.promotion_expander;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.foodapp.promotion_expander.domain.model.ExpanderEvent;
import com.foodapp.promotion_expander.domain.model.PromotionRules;
import com.foodapp.promotion_expander.domain.model.enums.MaskType;
import com.foodapp.promotion_expander.domain.service.ExpanderOrchestrator;
import com.foodapp.promotion_expander.infra.persistence.repository.ExpanderTrackerRepository;
import com.foodapp.promotion_expander.infra.persistence.repository.TimeSliceRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class ExpanderWorkflowIntegrationTest extends PostgresIntegrationTest {
    @Autowired ExpanderOrchestrator orchestrator;
    @Autowired TimeSliceRepository slices;
    @Autowired ExpanderTrackerRepository tracker;
    @Autowired ObjectMapper mapper;

    @Test
    void publishedDefinitionExpandsDuplicateIsIgnoredAndRollbackDeletes() throws Exception {
        UUID id = UUID.randomUUID();
        PromotionRules rules = mapper.readValue("""
            {"schedule_rules":{"timezone":"UTC","recurrence":{"type":"DAILY"},
              "intraday_windows":[{"start_time":"10:00:00","end_time":"12:00:00"}]},
             "effect":{"type":"PERCENTAGE_OFF_ORDER","value":10},
             "stacking_rules":{"priority":1,"behavior":"EXCLUSIVE"}}
            """, PromotionRules.class);
        OffsetDateTime start = OffsetDateTime.now(ZoneOffset.UTC).plusDays(1).withHour(0).withMinute(0).withSecond(0).withNano(0);
        var event = new ExpanderEvent(id, 4, UUID.randomUUID(), List.of(MaskType.STATUS), "PUBLISHED", start, start.plusDays(2), rules);
        orchestrator.processEvent(event);
        var expanded = slices.findByPromotionId(id);
        assertThat(expanded).hasSize(2).allSatisfy(slice -> {
            assertThat(slice.getPromotionId()).isEqualTo(id);
            assertThat(slice.getVersion()).isEqualTo(4);
            assertThat(slice.getId()).isNotNull();
        });
        orchestrator.processEvent(event);
        assertThat(slices.findByPromotionId(id)).hasSize(2);
        orchestrator.processEvent(new ExpanderEvent(id, 5, UUID.randomUUID(), List.of(MaskType.STATUS),
                "ROLLED_BACK", start, start.plusDays(2), rules));
        assertThat(slices.findByPromotionId(id)).isEmpty();
        assertThat(tracker.findByIdForUpdate(id).getStatus().name()).isEqualTo("DELETED");
        orchestrator.processEvent(event);
        assertThat(slices.findByPromotionId(id)).isEmpty();
    }
}
