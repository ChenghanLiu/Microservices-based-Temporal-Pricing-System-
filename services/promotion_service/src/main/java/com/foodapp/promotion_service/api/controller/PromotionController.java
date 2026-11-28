package com.foodapp.promotion_service.api.controller;

import com.foodapp.promotion_service.api.controller.dto.request.PromotionCreationDtoRequest;
import com.foodapp.promotion_service.api.controller.dto.request.PromotionUpdateRequest;
import com.foodapp.promotion_service.api.controller.dto.response.PromotionDetailDtoResponse;
import com.foodapp.promotion_service.api.controller.dto.response.PromotionSummaryDtoResponse;
import com.foodapp.promotion_service.domain.model.PromotionDomain;
import com.foodapp.promotion_service.domain.service.ActivityService;
import com.foodapp.promotion_service.fsm.enums.PromotionEvent;
import com.foodapp.promotion_service.fsm.enums.UserRole;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;
import java.security.Principal;

@RestController
@RequestMapping("/api/promotions")
@RequiredArgsConstructor
public class PromotionController {

    private final ActivityService activityService;

    @PostMapping("/create")
    @ResponseStatus(HttpStatus.CREATED)
    public PromotionSummaryDtoResponse createPromotion(@RequestBody @Valid PromotionCreationDtoRequest dto, Principal principal) {
        return PromotionSummaryDtoResponse.from(
                activityService.create(
                        dto.name(),
                        dto.description(),
                        dto.startDate(),
                        dto.endDate(),
                        principal.getName(),
                        dto.templateId(),
                        dto.rules()
                )
        );
    }

    // Get all the promotions
    @GetMapping("/all")
    public List<PromotionSummaryDtoResponse> getAllPromotions() {
        return activityService.findAll()
                .stream()
                .map(PromotionSummaryDtoResponse::from)
                .toList();
    }

    @GetMapping("/{id}")
    public PromotionDetailDtoResponse getPromotionById(@PathVariable UUID id) {
        PromotionDomain domain = activityService.findById(id);
        return PromotionDetailDtoResponse.from(domain);
    }

    @PutMapping("/update")
    public PromotionDetailDtoResponse updateDetails(@RequestBody @Valid PromotionUpdateRequest request, Principal principal) {
        PromotionDomain updated = activityService.updateDetails(new PromotionUpdateRequest(
                request.id(), request.version(), request.name(), request.description(), request.startDate(),
                request.endDate(), request.templateId(), request.ruleJson(), principal.getName()));
        return PromotionDetailDtoResponse.from(updated);
    }

    @PostMapping("/{id}/submit")
    public PromotionDetailDtoResponse submit(
            @PathVariable UUID id,
            Principal principal
    ) {
        PromotionDomain domain = activityService.submit(id, principal.getName());
        return PromotionDetailDtoResponse.from(domain);
    }

    @PostMapping("/{id}/approve")
    public PromotionDetailDtoResponse approve(
            @PathVariable UUID id,
            Principal principal
    ) {
        PromotionDomain domain = activityService.approve(id, principal.getName());
        return PromotionDetailDtoResponse.from(domain);
    }

    @PostMapping("/{id}/reject")
    public PromotionDetailDtoResponse reject(
            @PathVariable UUID id,
            Principal principal
    ) {
        PromotionDomain domain = activityService.reject(id, principal.getName());
        return PromotionDetailDtoResponse.from(domain);
    }

    @PostMapping("/{id}/publish")
    public PromotionDetailDtoResponse publish(
            @PathVariable UUID id,
            Principal principal
    ) {
        PromotionDomain domain = activityService.publish(id, principal.getName());
        return PromotionDetailDtoResponse.from(domain);
    }

    @PostMapping("/{id}/rollback")
    public PromotionDetailDtoResponse rollback(
            @PathVariable UUID id,
            Principal principal
    ) {
        PromotionDomain domain = activityService.rollBack(id, principal.getName(), UserRole.PUBLISHER);
        return PromotionDetailDtoResponse.from(domain);
    }

    @GetMapping("/{id}/actions")
    public List<PromotionEvent> getAvailableActions(
            @PathVariable UUID id,
            @RequestParam UserRole role
    ) {
        return activityService.getAvailableActions(id, role);
    }
}
