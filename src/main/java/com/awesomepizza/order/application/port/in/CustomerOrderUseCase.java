package com.awesomepizza.order.application.port.in;

import com.awesomepizza.order.domain.model.Order;
import com.awesomepizza.order.domain.model.OrderCode;

public interface CustomerOrderUseCase {

    PlaceOrderResult placeOrder(PlaceOrderCommand command);

    Order getOrderByCode(OrderCode orderCode);
}
