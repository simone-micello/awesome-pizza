package com.awesomepizza.order.adapter.in.web.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record OrderItemRequest(
        @NotBlank(message = "Pizza name must not be blank")
        @Size(max = 100, message = "Pizza name must not exceed 100 characters")
        String pizzaName,

        @NotNull(message = "Quantity is required")
        @Min(value = 1, message = "Quantity must be at least 1")
        @Max(value = 50, message = "Quantity must not exceed 50")
        Integer quantity,

        @Size(max = 255, message = "Item notes must not exceed 255 characters")
        String notes
) {
}
