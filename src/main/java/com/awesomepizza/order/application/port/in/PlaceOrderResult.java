package com.awesomepizza.order.application.port.in;

import com.awesomepizza.order.domain.model.Order;

public record PlaceOrderResult(Order order, boolean created) {
}
