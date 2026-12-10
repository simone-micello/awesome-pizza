package com.awesomepizza.order.adapter.in.web;

import com.awesomepizza.order.adapter.in.web.dto.CreateOrderRequest;
import com.awesomepizza.order.adapter.in.web.dto.OrderItemResponse;
import com.awesomepizza.order.adapter.in.web.dto.OrderResponse;
import com.awesomepizza.order.application.port.in.PlaceOrderCommand;
import com.awesomepizza.order.domain.model.Order;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class OrderWebMapper {

    public PlaceOrderCommand toCommand(CreateOrderRequest request, String idempotencyKey) {
        List<PlaceOrderCommand.OrderItemCommand> itemCommands = request.items().stream()
                .map(item -> new PlaceOrderCommand.OrderItemCommand(
                        item.pizzaName(),
                        item.quantity(),
                        item.notes()
                ))
                .toList();

        return new PlaceOrderCommand(request.customerName(), request.notes(), itemCommands, idempotencyKey);
    }

    public OrderResponse toResponse(Order order) {
        List<OrderItemResponse> itemResponses = order.getItems().stream()
                .map(item -> new OrderItemResponse(item.pizzaName(), item.quantity(), item.notes()))
                .toList();

        return new OrderResponse(
                order.getOrderCode().value(),
                order.getCustomerName(),
                order.getNotes(),
                order.getStatus(),
                itemResponses,
                order.getCreatedAt(),
                order.getStartedAt(),
                order.getCompletedAt()
        );
    }
}
