package com.awesomepizza.order.application.port.in;

import com.awesomepizza.order.domain.model.Order;
import com.awesomepizza.order.domain.model.OrderCode;

import java.util.List;
import java.util.Optional;

public interface KitchenOrderUseCase {

    List<Order> getPendingQueue();

    Optional<Order> getCurrentInProgressOrder();

    Order takeNextOrder();

    Order completeOrder(OrderCode orderCode);
}
