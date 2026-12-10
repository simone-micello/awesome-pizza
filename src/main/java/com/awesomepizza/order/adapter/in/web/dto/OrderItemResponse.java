package com.awesomepizza.order.adapter.in.web.dto;

public record OrderItemResponse(
        String pizzaName,
        int quantity,
        String notes
) {
}
