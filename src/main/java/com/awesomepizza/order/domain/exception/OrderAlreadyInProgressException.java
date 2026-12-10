package com.awesomepizza.order.domain.exception;

public class OrderAlreadyInProgressException extends OrderDomainException {

    public OrderAlreadyInProgressException() {
        super("An order is already in progress; complete it before taking the next one");
    }
}
