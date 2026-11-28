package com.foodapp.promotion_service.domain.service;

import com.foodapp.promotion_service.domain.model.PromotionChangedEventPayload;
import com.foodapp.promotion_service.domain.model.PromotionDomain;
import com.foodapp.promotion_service.domain.model.enums.MaskType;
import com.foodapp.promotion_service.fsm.enums.PromotionStatus;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class OutboxEventEmitterTest {
    private final PromotionOutboxService outbox = mock(PromotionOutboxService.class);
    private final OutboxEventEmitter emitter = new OutboxEventEmitter(outbox);

    @Test
    void rollbackPublishesTombstoneWithNewVersion() {
        var old = PromotionDomain.builder().id(UUID.randomUUID()).status(PromotionStatus.PUBLISHED).version(4).build();
        var next = old.toBuilder().status(PromotionStatus.ROLLED_BACK).version(5).build();
        emitter.emitPromotionChangeIfNeeded(old, next);
        var payload = ArgumentCaptor.forClass(PromotionChangedEventPayload.class);
        verify(outbox).saveOutbox(payload.capture());
        assertThat(payload.getValue().promotionVersion()).isEqualTo(5);
        assertThat(payload.getValue().status()).isEqualTo("ROLLED_BACK");
        assertThat(payload.getValue().changeMask()).contains(MaskType.STATUS);
    }

    @Test
    void draftCreationAndUnchangedPublishedDataDoNotPublish() {
        var draft = PromotionDomain.builder().status(PromotionStatus.DRAFT).build();
        emitter.emitPromotionChangeIfNeeded(null, draft);
        var published = draft.toBuilder().status(PromotionStatus.PUBLISHED).build();
        emitter.emitPromotionChangeIfNeeded(published, published);
        verifyNoInteractions(outbox);
    }
}
