package com.awesomepizza.order.adapter.in.web.dto;

import com.awesomepizza.order.domain.model.OrderStatus;

import java.time.Instant;
import java.util.List;

public record OrderResponse(
        String orderCode,
        String customerName,
        String notes,
        OrderStatus status,
        List<OrderItemResponse> items,
        Instant createdAt,
        Instant startedAt,
        Instant completedAt
) {
}
