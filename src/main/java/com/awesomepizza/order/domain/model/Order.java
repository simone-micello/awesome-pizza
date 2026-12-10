package com.awesomepizza.order.domain.model;

import com.awesomepizza.order.domain.exception.InvalidOrderException;
import com.awesomepizza.order.domain.exception.InvalidOrderStateException;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

public final class Order {

    public static final int MAX_ITEMS = 20;
    public static final int MAX_CUSTOMER_NAME_LENGTH = 100;
    public static final int MAX_NOTES_LENGTH = 500;

    private final OrderCode orderCode;
    private final String customerName;
    private final String notes;
    private final List<OrderItem> items;
    private OrderStatus status;
    private final Instant createdAt;
    private Instant startedAt;
    private Instant completedAt;

    private Order(
            OrderCode orderCode,
            String customerName,
            String notes,
            List<OrderItem> items,
            OrderStatus status,
            Instant createdAt,
            Instant startedAt,
            Instant completedAt
    ) {
        this.orderCode = Objects.requireNonNull(orderCode, "orderCode must not be null");
        this.customerName = customerName;
        this.notes = notes;
        this.items = List.copyOf(items);
        this.status = Objects.requireNonNull(status, "status must not be null");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
        this.startedAt = startedAt;
        this.completedAt = completedAt;
    }

    public static Order place(
            OrderCode orderCode,
            String customerName,
            String notes,
            List<OrderItem> items,
            Instant createdAt
    ) {
        if (orderCode == null) {
            throw new InvalidOrderException("Order code must not be null");
        }
        if (createdAt == null) {
            throw new InvalidOrderException("Created timestamp must not be null");
        }
        if (items == null || items.isEmpty()) {
            throw new InvalidOrderException("Order must contain at least one pizza item");
        }
        if (items.size() > MAX_ITEMS) {
            throw new InvalidOrderException("Order must not contain more than " + MAX_ITEMS + " items");
        }
        if (items.stream().anyMatch(Objects::isNull)) {
            throw new InvalidOrderException("Order items must not contain null");
        }
        String normalizedCustomerName = normalizeOptionalText(customerName, MAX_CUSTOMER_NAME_LENGTH, "Customer name");
        String normalizedNotes = normalizeOptionalText(notes, MAX_NOTES_LENGTH, "Order notes");
        return new Order(
                orderCode,
                normalizedCustomerName,
                normalizedNotes,
                items,
                OrderStatus.PENDING,
                createdAt,
                null,
                null
        );
    }

    public static Order reconstitute(
            OrderCode orderCode,
            String customerName,
            String notes,
            List<OrderItem> items,
            OrderStatus status,
            Instant createdAt,
            Instant startedAt,
            Instant completedAt
    ) {
        return new Order(orderCode, customerName, notes, items, status, createdAt, startedAt, completedAt);
    }

    public void startPreparation(Instant startedAt) {
        if (startedAt == null) {
            throw new InvalidOrderException("Started timestamp must not be null");
        }
        if (!status.canTransitionTo(OrderStatus.IN_PROGRESS)) {
            throw new InvalidOrderStateException(orderCode, status, OrderStatus.IN_PROGRESS);
        }
        this.status = OrderStatus.IN_PROGRESS;
        this.startedAt = startedAt;
    }

    public void complete(Instant completedAt) {
        if (completedAt == null) {
            throw new InvalidOrderException("Completed timestamp must not be null");
        }
        if (!status.canTransitionTo(OrderStatus.COMPLETED)) {
            throw new InvalidOrderStateException(orderCode, status, OrderStatus.COMPLETED);
        }
        this.status = OrderStatus.COMPLETED;
        this.completedAt = completedAt;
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

    public OrderCode getOrderCode() {
        return orderCode;
    }

    public String getCustomerName() {
        return customerName;
    }

    public String getNotes() {
        return notes;
    }

    public List<OrderItem> getItems() {
        return items;
    }

    public OrderStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Order other)) {
            return false;
        }
        return Objects.equals(orderCode, other.orderCode);
    }

    @Override
    public int hashCode() {
        return Objects.hash(orderCode);
    }
}
