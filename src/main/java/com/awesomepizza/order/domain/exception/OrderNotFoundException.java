package com.awesomepizza.order.domain.exception;

import com.awesomepizza.order.domain.model.OrderCode;

public class OrderNotFoundException extends OrderDomainException {

    private final OrderCode orderCode;

    public OrderNotFoundException(OrderCode orderCode) {
        super("Order not found with code: " + orderCode.value());
        this.orderCode = orderCode;
    }

    public OrderCode getOrderCode() {
        return orderCode;
    }
}
