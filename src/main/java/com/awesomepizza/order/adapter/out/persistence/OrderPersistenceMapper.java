package com.awesomepizza.order.adapter.out.persistence;

import com.awesomepizza.order.domain.model.Order;
import com.awesomepizza.order.domain.model.OrderCode;
import com.awesomepizza.order.domain.model.OrderItem;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class OrderPersistenceMapper {

    public Order toDomain(OrderJpaEntity entity) {
        List<OrderItem> domainItems = entity.getItems().stream()
                .map(item -> new OrderItem(item.getPizzaName(), item.getQuantity(), item.getNotes()))
                .toList();

        return Order.reconstitute(
                OrderCode.of(entity.getOrderCode()),
                entity.getCustomerName(),
                entity.getNotes(),
                domainItems,
                entity.getStatus(),
                entity.getCreatedAt(),
                entity.getStartedAt(),
                entity.getCompletedAt()
        );
    }

    public OrderJpaEntity toNewJpaEntity(Order order) {
        return toNewJpaEntity(order, null, null);
    }

    public OrderJpaEntity toNewJpaEntity(Order order, String idempotencyKey, String requestHash) {
        OrderJpaEntity entity = new OrderJpaEntity(
                order.getOrderCode().value(),
                order.getCustomerName(),
                order.getNotes(),
                order.getStatus(),
                idempotencyKey,
                requestHash,
                order.getCreatedAt(),
                order.getStartedAt(),
                order.getCompletedAt()
        );
        for (OrderItem item : order.getItems()) {
            entity.addItem(new OrderItemJpaEntity(item.pizzaName(), item.quantity(), item.notes()));
        }
        return entity;
    }

    public void updateJpaEntity(OrderJpaEntity target, Order source) {
        target.setStatus(source.getStatus());
        target.setStartedAt(source.getStartedAt());
        target.setCompletedAt(source.getCompletedAt());
    }
}
