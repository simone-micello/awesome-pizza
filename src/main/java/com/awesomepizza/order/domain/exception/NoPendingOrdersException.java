package com.awesomepizza.order.domain.exception;

public class NoPendingOrdersException extends OrderDomainException {

    public NoPendingOrdersException() {
        super("There are no pending orders in the queue");
    }
}
