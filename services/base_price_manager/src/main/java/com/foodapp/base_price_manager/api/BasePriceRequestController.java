package com.foodapp.base_price_manager.api;

import com.foodapp.base_price_manager.application.BasePriceRequestService;
import com.foodapp.base_price_manager.domain.fsm.BasePriceEvent;
import com.foodapp.base_price_manager.domain.fsm.BasePriceStatus;
import com.foodapp.base_price_manager.infrastructure.persistence.entity.BasePriceChangeRequestEntity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.net.URI;
import java.security.Principal;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/base-price-requests")
public class BasePriceRequestController {
    private final BasePriceRequestService service;
    public BasePriceRequestController(BasePriceRequestService service) { this.service = service; }
    public record CreateRequest(@NotNull @Positive Long tenantId, @NotNull @Positive Long storeId,
        @NotNull @Positive Long skuId, @NotNull @PositiveOrZero Long userSegId,
        @NotNull @PositiveOrZero Long channelId, @NotNull Instant startAtUtc,
        @NotNull @DecimalMin("0.00") @DecimalMax("21474836.47") @Digits(integer=8, fraction=2) BigDecimal basePrice,
        @NotBlank @Pattern(regexp="[A-Z]{3}") String currency, @Size(max=2000) String reason) {}
    public record TransitionRequest(@NotNull BasePriceEvent event, @NotNull @PositiveOrZero Long expectedVersion,
                                    @Size(max=2000) String reason) {}
    public record Response(Long id, Long version, BasePriceStatus status, Long tenantId, Long storeId, Long skuId,
        Long userSegId, Long channelId, Instant startAtUtc, BigDecimal basePrice, String currency,
        String createdBy, String updatedBy, String rejectReason) {
        public static Response from(BasePriceChangeRequestEntity e) {
            return new Response(e.getId(), e.getVersion(), e.getStatus(), e.getTenantId(), e.getStoreId(), e.getSkuId(),
                e.getUserSegId(), e.getChannelId(), e.getStartAtUtc(), e.getBasePrice(), e.getCurrency(),
                e.getCreatedBy(), e.getUpdatedBy(), e.getRejectReason());
        }
    }
    @PostMapping
    public ResponseEntity<Response> create(@Valid @RequestBody CreateRequest request, Principal actor) {
        var result = service.create(request, actor.getName());
        return ResponseEntity.created(URI.create("/api/base-price-requests/" + result.id())).body(result);
    }
    @GetMapping("/{id}")
    public Response get(@PathVariable Long id) { return service.get(id); }
    @PostMapping("/{id}/transitions")
    public Response transition(@PathVariable Long id, @Valid @RequestBody TransitionRequest request, Principal actor) {
        return service.transition(id, request.event(), request.expectedVersion(), request.reason(), actor.getName());
    }
}
