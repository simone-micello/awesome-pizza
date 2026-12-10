package com.awesomepizza.order.domain.model;

import com.awesomepizza.order.domain.exception.InvalidOrderException;

import java.security.SecureRandom;
import java.util.Locale;

public record OrderCode(String value) {

    private static final String PREFIX = "AP-";
    private static final String ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final int CODE_LENGTH = 12;
    private static final int MAX_LENGTH = 32;
    private static final SecureRandom RANDOM = new SecureRandom();

    public OrderCode {
        if (value == null || value.isBlank()) {
            throw new InvalidOrderException("Order code must not be blank");
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if (normalized.length() > MAX_LENGTH) {
            throw new InvalidOrderException("Order code must not exceed " + MAX_LENGTH + " characters");
        }
        value = normalized;
    }

    public static OrderCode generate() {
        StringBuilder builder = new StringBuilder(PREFIX.length() + CODE_LENGTH);
        builder.append(PREFIX);
        for (int i = 0; i < CODE_LENGTH; i++) {
            builder.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return new OrderCode(builder.toString());
    }

    public static OrderCode of(String value) {
        return new OrderCode(value);
    }
}
