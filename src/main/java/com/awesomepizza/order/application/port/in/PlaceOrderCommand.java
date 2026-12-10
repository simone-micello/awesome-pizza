package com.awesomepizza.order.application.port.in;

import java.util.List;

public record PlaceOrderCommand(
        String customerName,
        String notes,
        List<OrderItemCommand> items,
        String idempotencyKey
) {
    public PlaceOrderCommand(String customerName, String notes, List<OrderItemCommand> items) {
        this(customerName, notes, items, null);
    }

    public record OrderItemCommand(
            String pizzaName,
            int quantity,
            String notes
    ) {
    }
}
