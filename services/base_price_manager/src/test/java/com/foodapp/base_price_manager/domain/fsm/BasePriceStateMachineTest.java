package com.foodapp.base_price_manager.domain.fsm;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class BasePriceStateMachineTest {
    @Test void onlySubmittedRequestsMayBeApproved() {
        assertEquals(BasePriceStatus.APPROVED,BasePriceStateMachine.transition(BasePriceStatus.SUBMITTED,BasePriceEvent.APPROVE));
        assertThrows(IllegalStateException.class,()->BasePriceStateMachine.transition(BasePriceStatus.APPROVED,BasePriceEvent.APPROVE));
        assertThrows(IllegalStateException.class,()->BasePriceStateMachine.transition(BasePriceStatus.REJECTED,BasePriceEvent.APPROVE));
    }
    @Test void cancellationIsTerminal() {
        assertEquals(BasePriceStatus.CANCELLED,BasePriceStateMachine.transition(BasePriceStatus.SUBMITTED,BasePriceEvent.CANCEL));
        assertThrows(IllegalStateException.class,()->BasePriceStateMachine.transition(BasePriceStatus.CANCELLED,BasePriceEvent.REJECT));
    }
}
