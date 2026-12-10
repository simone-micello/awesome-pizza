package com.awesomepizza.order.domain.exception;

import com.awesomepizza.order.domain.model.OrderCode;
import com.awesomepizza.order.domain.model.OrderStatus;

public class InvalidOrderStateException extends OrderDomainException {

    private final OrderCode orderCode;
    private final OrderStatus currentStatus;
    private final OrderStatus targetStatus;

    public InvalidOrderStateException(OrderCode orderCode, OrderStatus currentStatus, OrderStatus targetStatus) {
        super("Cannot transition order %s from %s to %s".formatted(orderCode.value(), currentStatus, targetStatus));
        this.orderCode = orderCode;
        this.currentStatus = currentStatus;
        this.targetStatus = targetStatus;
    }

    public OrderCode getOrderCode() {
        return orderCode;
    }

    public OrderStatus getCurrentStatus() {
        return currentStatus;
    }

    public OrderStatus getTargetStatus() {
        return targetStatus;
    }
}
