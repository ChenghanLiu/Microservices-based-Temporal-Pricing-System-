package com.foodapp.base_price_manager.domain.fsm;

public class BasePriceStateMachine {
    public static BasePriceStatus transition(BasePriceStatus status, BasePriceEvent event) {
        return switch (event) {
            case APPROVE -> require(status, BasePriceStatus.SUBMITTED, BasePriceStatus.APPROVED);
            case REJECT -> require(status, BasePriceStatus.SUBMITTED, BasePriceStatus.REJECTED);
            case CANCEL -> require(status, BasePriceStatus.SUBMITTED, BasePriceStatus.CANCELLED);
            case SUBMIT -> throw new IllegalArgumentException("Create a new request to submit a price change");
        };
    }

    private static BasePriceStatus require(BasePriceStatus actual, BasePriceStatus expected, BasePriceStatus next) {
        if (actual != expected) throw new IllegalStateException("Cannot transition from " + actual + " to " + next);
        return next;
    }
}
