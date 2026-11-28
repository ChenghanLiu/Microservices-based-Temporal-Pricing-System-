package com.foodapp.promotion_service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.foodapp.promotion_service.domain.model.PromotionRules;
import com.foodapp.promotion_service.domain.service.ActivityService;
import com.foodapp.promotion_service.fsm.enums.UserRole;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class PromotionWorkflowIntegrationTest extends PostgresIntegrationTest {
    @Autowired ActivityService activities;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper mapper;

    @AfterEach void clearActor() { SecurityContextHolder.clearContext(); }

    @Test
    void approvalPublicationAndRollbackPersistVersionedOutboxAndAuditAtomically() throws Exception {
        PromotionRules rules = mapper.readValue("""
                {"schedule_rules":{"timezone":"UTC","recurrence":{"type":"DAILY"},
                  "intraday_windows":[{"start_time":"10:00:00","end_time":"12:00:00"}]},
                 "effect":{"type":"PERCENTAGE_OFF_ORDER","value":10},
                 "stacking_rules":{"priority":1,"behavior":"EXCLUSIVE"}}
                """, PromotionRules.class);
        actor("creator", "ROLE_USER");
        var created = activities.create("Lunch", "Lunch offer", OffsetDateTime.now().plusDays(1),
                OffsetDateTime.now().plusDays(3), "creator", null, rules);
        activities.submit(created.getId(), "creator");
        actor("reviewer", "ROLE_ADMIN");
        activities.approve(created.getId(), "reviewer");
        actor("publisher", "ROLE_ADMIN");
        var published = activities.publish(created.getId(), "publisher");
        assertThat(published.getVersion()).isEqualTo(4);
        assertThat(jdbc.queryForObject("SELECT payload->>'promotionVersion' FROM promotion_outbox WHERE aggregate_id = ?",
                String.class, created.getId())).isEqualTo("4");
        var rolledBack = activities.rollBack(created.getId(), "publisher", UserRole.PUBLISHER);
        assertThat(rolledBack.getVersion()).isEqualTo(5);
        assertThat(jdbc.queryForList("SELECT payload->>'status' FROM promotion_outbox WHERE aggregate_id = ? ORDER BY aggregate_version",
                String.class, created.getId())).containsExactly("PUBLISHED", "ROLLED_BACK");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM audit_log WHERE entity_id = ?", Integer.class, created.getId())).isEqualTo(5);
    }

    private void actor(String subject, String role) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                subject, null, List.of(new SimpleGrantedAuthority(role))));
    }
}
