package com.awesomepizza.order.domain.model;

import com.awesomepizza.order.domain.exception.InvalidOrderException;

public record OrderItem(String pizzaName, int quantity, String notes) {

    public static final int MAX_PIZZA_NAME_LENGTH = 100;
    public static final int MAX_QUANTITY = 50;
    public static final int MAX_NOTES_LENGTH = 255;

    public OrderItem {
        if (pizzaName == null || pizzaName.isBlank()) {
            throw new InvalidOrderException("Pizza name must not be blank");
        }
        String normalizedPizzaName = pizzaName.trim();
        if (normalizedPizzaName.length() > MAX_PIZZA_NAME_LENGTH) {
            throw new InvalidOrderException("Pizza name must not exceed " + MAX_PIZZA_NAME_LENGTH + " characters");
        }
        if (quantity < 1 || quantity > MAX_QUANTITY) {
            throw new InvalidOrderException("Quantity must be between 1 and " + MAX_QUANTITY);
        }
        String normalizedNotes = normalizeOptionalText(notes, MAX_NOTES_LENGTH, "Item notes");
        pizzaName = normalizedPizzaName;
        notes = normalizedNotes;
    }

    private static String normalizeOptionalText(String text, int maxLength, String fieldName) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String trimmed = text.trim();
        if (trimmed.length() > maxLength) {
            throw new InvalidOrderException(fieldName + " must not exceed " + maxLength + " characters");
        }
        return trimmed;
    }
}
