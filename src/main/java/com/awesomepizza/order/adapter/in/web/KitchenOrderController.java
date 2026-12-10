package com.awesomepizza.order.adapter.in.web;

import com.awesomepizza.order.adapter.in.web.dto.OrderResponse;
import com.awesomepizza.order.application.port.in.KitchenOrderUseCase;
import com.awesomepizza.order.domain.model.Order;
import com.awesomepizza.order.domain.model.OrderCode;
import com.awesomepizza.shared.config.OpenApiConfig;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/kitchen/orders")
@SecurityRequirement(name = OpenApiConfig.BASIC_AUTH_SCHEME)
@ApiResponse(responseCode = "401", description = "Missing or invalid kitchen credentials")
@ApiResponse(responseCode = "403", description = "Insufficient role (PIZZAIOLO required)")
@Tag(name = "Kitchen Orders", description = "Protected endpoints for the pizzaiolo to manage the FIFO order queue")
public class KitchenOrderController {

    private final KitchenOrderUseCase kitchenOrderUseCase;
    private final OrderWebMapper webMapper;

    public KitchenOrderController(KitchenOrderUseCase kitchenOrderUseCase, OrderWebMapper webMapper) {
        this.kitchenOrderUseCase = kitchenOrderUseCase;
        this.webMapper = webMapper;
    }

    @GetMapping("/queue")
    @Operation(summary = "List pending orders in FIFO chronological order")
    @ApiResponse(responseCode = "200", description = "Pending orders ordered by arrival time")
    public ResponseEntity<List<OrderResponse>> getPendingQueue() {
        List<OrderResponse> queue = kitchenOrderUseCase.getPendingQueue().stream()
                .map(webMapper::toResponse)
                .toList();
        return ResponseEntity.ok(queue);
    }

    @GetMapping("/current")
    @Operation(summary = "Get the order currently in progress, if any")
    @ApiResponse(responseCode = "200", description = "Order currently in progress")
    @ApiResponse(responseCode = "204", description = "No order currently in progress")
    public ResponseEntity<OrderResponse> getCurrentInProgressOrder() {
        return kitchenOrderUseCase.getCurrentInProgressOrder()
                .map(webMapper::toResponse)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PostMapping("/next")
    @Operation(summary = "Take the next pending order from the FIFO queue into preparation")
    @ApiResponse(responseCode = "200", description = "Next order moved to IN_PROGRESS")
    @ApiResponse(responseCode = "404", description = "No pending orders in the queue")
    @ApiResponse(responseCode = "409", description = "Another order is already in progress")
    public ResponseEntity<OrderResponse> takeNextOrder() {
        Order order = kitchenOrderUseCase.takeNextOrder();
        return ResponseEntity.ok(webMapper.toResponse(order));
    }

    @PostMapping("/{orderCode}/complete")
    @Operation(summary = "Mark the specified IN_PROGRESS order as COMPLETED")
    @ApiResponse(responseCode = "200", description = "Order marked as COMPLETED")
    @ApiResponse(responseCode = "404", description = "Order not found")
    @ApiResponse(responseCode = "409", description = "Order is not in IN_PROGRESS state")
    public ResponseEntity<OrderResponse> completeOrder(@PathVariable String orderCode) {
        Order order = kitchenOrderUseCase.completeOrder(OrderCode.of(orderCode));
        return ResponseEntity.ok(webMapper.toResponse(order));
    }
}
