package com.awesomepizza.order.adapter.in.web.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CreateOrderRequest(
        @Size(max = 100, message = "Customer name must not exceed 100 characters")
        String customerName,

        @Size(max = 500, message = "Order notes must not exceed 500 characters")
        String notes,

        @NotEmpty(message = "Order must contain at least one pizza item")
        @Size(max = 20, message = "Order must not contain more than 20 items")
        List<@NotNull(message = "Order item must not be null") @Valid OrderItemRequest> items
) {
}
