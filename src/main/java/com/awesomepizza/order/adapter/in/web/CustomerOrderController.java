package com.awesomepizza.order.adapter.in.web;

import com.awesomepizza.order.adapter.in.web.dto.CreateOrderRequest;
import com.awesomepizza.order.adapter.in.web.dto.OrderResponse;
import com.awesomepizza.order.application.port.in.CustomerOrderUseCase;
import com.awesomepizza.order.application.port.in.PlaceOrderResult;
import com.awesomepizza.order.domain.model.Order;
import com.awesomepizza.order.domain.model.OrderCode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;

@RestController
@RequestMapping("/api/v1/orders")
@Tag(name = "Customer Orders", description = "Public endpoints for placing and tracking pizza orders")
public class CustomerOrderController {

    private final CustomerOrderUseCase customerOrderUseCase;
    private final OrderWebMapper webMapper;

    public CustomerOrderController(CustomerOrderUseCase customerOrderUseCase, OrderWebMapper webMapper) {
        this.customerOrderUseCase = customerOrderUseCase;
        this.webMapper = webMapper;
    }

    @PostMapping
    @Operation(summary = "Place a new pizza order without registration")
    @ApiResponse(responseCode = "201", description = "Order created and tracking code assigned")
    @ApiResponse(responseCode = "200", description = "Existing order returned for matching Idempotency-Key replay")
    @ApiResponse(responseCode = "400", description = "Invalid order payload or Idempotency-Key header")
    @ApiResponse(responseCode = "409", description = "Idempotency-Key already used with a different order payload")
    public ResponseEntity<OrderResponse> placeOrder(
            @Parameter(
                    in = ParameterIn.HEADER,
                    name = "Idempotency-Key",
                    description = "Optional client-generated key (max 128 chars) to safely retry order creation",
                    required = false
            )
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CreateOrderRequest request
    ) {
        PlaceOrderResult result = customerOrderUseCase.placeOrder(webMapper.toCommand(request, idempotencyKey));
        OrderResponse response = webMapper.toResponse(result.order());

        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{orderCode}")
                .buildAndExpand(response.orderCode())
                .toUri();

        if (result.created()) {
            return ResponseEntity.created(location).body(response);
        }
        return ResponseEntity.ok().location(location).body(response);
    }

    @GetMapping("/{orderCode}")
    @Operation(summary = "Track an order by its order code")
    @ApiResponse(responseCode = "200", description = "Order details and current status")
    @ApiResponse(responseCode = "404", description = "Order not found")
    public ResponseEntity<OrderResponse> getOrder(@PathVariable String orderCode) {
        Order order = customerOrderUseCase.getOrderByCode(OrderCode.of(orderCode));
        return ResponseEntity.ok(webMapper.toResponse(order));
    }
}
