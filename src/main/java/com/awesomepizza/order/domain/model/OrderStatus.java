package com.awesomepizza.order.domain.model;

public enum OrderStatus {
    PENDING,
    IN_PROGRESS,
    COMPLETED;

    public boolean canTransitionTo(OrderStatus target) {
        if (target == null) {
            return false;
        }
        return switch (this) {
            case PENDING -> target == IN_PROGRESS;
            case IN_PROGRESS -> target == COMPLETED;
            case COMPLETED -> false;
        };
    }
}
