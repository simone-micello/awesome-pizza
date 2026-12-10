package com.awesomepizza.order.application.port.out;

import com.awesomepizza.order.domain.model.Order;
import com.awesomepizza.order.domain.model.OrderCode;

import java.util.List;
import java.util.Optional;

public interface OrderRepositoryPort {

    Order save(Order order);

    Order saveNewIdempotent(Order order, String idempotencyKey, String requestHash);

    Optional<StoredIdempotentOrder> findByIdempotencyKey(String idempotencyKey);

    Optional<Order> findByOrderCode(OrderCode orderCode);

    Optional<Order> findByOrderCodeForUpdate(OrderCode orderCode);

    List<Order> findPendingOrdersFifo();

    Optional<Order> findInProgressOrder();

    boolean existsInProgressOrder();

    Optional<Order> findNextPendingOrderForUpdate();

    record StoredIdempotentOrder(Order order, String requestHash) {
    }
}
