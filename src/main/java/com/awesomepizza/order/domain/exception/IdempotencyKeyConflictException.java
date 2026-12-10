package com.awesomepizza.order.domain.exception;

public class IdempotencyKeyConflictException extends OrderDomainException {

    private final String idempotencyKey;

    public IdempotencyKeyConflictException(String idempotencyKey) {
        super("Idempotency-Key '%s' was already used with a different order payload".formatted(idempotencyKey));
        this.idempotencyKey = idempotencyKey;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }
}
