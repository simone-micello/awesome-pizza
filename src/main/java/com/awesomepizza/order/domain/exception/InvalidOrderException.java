package com.awesomepizza.order.domain.exception;

public class InvalidOrderException extends OrderDomainException {

    public InvalidOrderException(String message) {
        super(message);
    }
}
