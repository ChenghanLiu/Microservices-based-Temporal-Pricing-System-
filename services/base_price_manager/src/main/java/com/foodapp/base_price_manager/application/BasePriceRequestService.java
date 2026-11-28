package com.foodapp.base_price_manager.application;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foodapp.base_price_manager.api.BasePriceRequestController.CreateRequest;
import com.foodapp.base_price_manager.api.BasePriceRequestController.Response;
import com.foodapp.base_price_manager.common.exception.OptimisticLockException;
import com.foodapp.base_price_manager.common.time.ClockProvider;
import com.foodapp.base_price_manager.domain.fsm.*;
import com.foodapp.base_price_manager.infrastructure.audit.AuditService;
import com.foodapp.base_price_manager.infrastructure.persistence.entity.BasePriceChangeRequestEntity;
import com.foodapp.base_price_manager.infrastructure.persistence.repository.BasePriceChangeRequestWriteRepository;
import com.foodapp.base_price_manager.infrastructure.persistence.repository.PriceOutboxRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BasePriceRequestService {
    private final BasePriceChangeRequestWriteRepository requests;
    private final AuditService audit;
    private final PriceOutboxRepository outbox;
    private final ClockProvider clock;
    private final ObjectMapper mapper;
    public BasePriceRequestService(BasePriceChangeRequestWriteRepository requests, AuditService audit,
        PriceOutboxRepository outbox, ClockProvider clock, ObjectMapper mapper) {
        this.requests = requests; this.audit = audit; this.outbox = outbox; this.clock = clock; this.mapper = mapper;
    }
    @Transactional
    public Response create(CreateRequest r, String actor) {
        var e = BasePriceChangeRequestEntity.createSubmitted(r.tenantId(), r.storeId(), r.skuId(), r.userSegId(),
            r.channelId(), r.startAtUtc(), r.basePrice(), r.reason(), actor, clock.nowInstant());
        e.setCurrency(r.currency());
        var saved = requests.save(e);
        audit.recordBasePriceChangeRequest(saved.getId(), saved.getVersion(), "CREATE", actor, "ADMIN", "SUBMIT", null, json(Response.from(saved)));
        return Response.from(saved);
    }
    @Transactional(readOnly=true)
    public Response get(Long id) { return Response.from(requests.getOrThrow(id)); }
    @Transactional
    public Response transition(Long id, BasePriceEvent event, Long expectedVersion, String reason, String actor) {
        var e = requests.getOrThrow(id);
        if (!e.getVersion().equals(expectedVersion)) throw new OptimisticLockException("Request version has changed");
        if (event == BasePriceEvent.REJECT && (reason == null || reason.isBlank())) throw new IllegalArgumentException("Rejection reason is required");
        var before = json(Response.from(e));
        e.setStatus(BasePriceStateMachine.transition(e.getStatus(), event));
        e.setUpdatedBy(actor); e.setUpdatedAt(clock.nowInstant());
        if (event == BasePriceEvent.REJECT) e.setRejectReason(reason);
        var saved = requests.save(e);
        if (event == BasePriceEvent.APPROVE) outbox.enqueue(saved);
        audit.recordBasePriceChangeRequest(saved.getId(), saved.getVersion(), "TRANSITION", actor, "ADMIN", event.name(), before, json(Response.from(saved)));
        return Response.from(saved);
    }
    @Transactional
    public void approved(Long id, String actor) {
        transition(id, BasePriceEvent.APPROVE, requests.getOrThrow(id).getVersion(), null, actor);
    }
    private String json(Object value) {
        try { return mapper.writeValueAsString(value); }
        catch (JsonProcessingException e) { throw new IllegalStateException("Cannot serialize audit record", e); }
    }
}
