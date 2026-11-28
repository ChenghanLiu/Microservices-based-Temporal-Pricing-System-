package com.foodapp.base_price_manager.application;

import com.foodapp.base_price_manager.api.BasePriceRequestController.CreateRequest;
import com.foodapp.base_price_manager.common.exception.OptimisticLockException;
import com.foodapp.base_price_manager.domain.fsm.*;
import com.foodapp.base_price_manager.infrastructure.audit.AuditService;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@SpringBootTest(properties={"app.outbox.enabled=false","jwt.secret=integration-test-secret-at-least-32-bytes"})
@Testcontainers(disabledWithoutDocker=true)
class BasePriceWorkflowIntegrationTest {
    @Container static PostgreSQLContainer<?> postgres=new PostgreSQLContainer<>("postgres:16-alpine");
    @DynamicPropertySource static void database(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url",postgres::getJdbcUrl);r.add("spring.datasource.username",postgres::getUsername);r.add("spring.datasource.password",postgres::getPassword);
    }
    @Autowired BasePriceRequestService service;
    @Autowired JdbcTemplate jdbc;
    @SpyBean AuditService audit;
    @BeforeEach void clear() { jdbc.execute("TRUNCATE base_price_manager.price_outbox,base_price_manager.audit_log,base_price_manager.base_price_change_request RESTART IDENTITY"); }
    CreateRequest request() { return new CreateRequest(1L,10L,100L,0L,1L,Instant.parse("2026-01-01T00:00:00Z"),new BigDecimal("9.99"),"CAD","test"); }
    @Test void approvalCreatesAuditedDurableEventAndRejectsStaleVersion() {
        var created=service.create(request(),"alice");
        var approved=service.transition(created.id(),BasePriceEvent.APPROVE,created.version(),null,"bob");
        assertEquals(BasePriceStatus.APPROVED,approved.status());
        assertEquals(2,jdbc.queryForObject("SELECT count(*) FROM base_price_manager.audit_log",Integer.class));
        var payload=jdbc.queryForObject("SELECT payload FROM base_price_manager.price_outbox",String.class);
        assertTrue(payload.contains("\"effectivePriceCents\":999"));
        assertThrows(OptimisticLockException.class,()->service.transition(created.id(),BasePriceEvent.APPROVE,created.version(),null,"bob"));
        assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM base_price_manager.price_outbox",Integer.class));
    }
    @Test void auditFailureRollsBackStatusAndOutboxTogether() {
        var created=service.create(request(),"alice");
        doThrow(new IllegalStateException("audit unavailable")).when(audit).recordBasePriceChangeRequest(anyLong(),anyLong(),eq("TRANSITION"),anyString(),anyString(),anyString(),anyString(),anyString());
        assertThrows(IllegalStateException.class,()->service.transition(created.id(),BasePriceEvent.APPROVE,created.version(),null,"bob"));
        assertEquals(BasePriceStatus.SUBMITTED,service.get(created.id()).status());
        assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM base_price_manager.price_outbox",Integer.class));
    }
    @Test void rejectionRequiresReasonAndDoesNotPublishPrice() {
        var created=service.create(request(),"alice");
        assertThrows(IllegalArgumentException.class,()->service.transition(created.id(),BasePriceEvent.REJECT,created.version()," ","bob"));
        var rejected=service.transition(created.id(),BasePriceEvent.REJECT,created.version(),"Wrong price","bob");
        assertEquals(BasePriceStatus.REJECTED,rejected.status());
        assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM base_price_manager.price_outbox",Integer.class));
    }
}
