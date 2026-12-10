package com.awesomepizza.order.application.service;

import com.awesomepizza.order.application.port.in.CustomerOrderUseCase;
import com.awesomepizza.order.application.port.in.KitchenOrderUseCase;
import com.awesomepizza.order.application.port.in.PlaceOrderCommand;
import com.awesomepizza.order.application.port.in.PlaceOrderResult;
import com.awesomepizza.order.application.port.out.DuplicateIdempotencyKeyException;
import com.awesomepizza.order.application.port.out.OrderRepositoryPort;
import com.awesomepizza.order.domain.exception.IdempotencyKeyConflictException;
import com.awesomepizza.order.domain.exception.InvalidOrderException;
import com.awesomepizza.order.domain.exception.NoPendingOrdersException;
import com.awesomepizza.order.domain.exception.OrderAlreadyInProgressException;
import com.awesomepizza.order.domain.exception.OrderNotFoundException;
import com.awesomepizza.order.domain.model.Order;
import com.awesomepizza.order.domain.model.OrderCode;
import com.awesomepizza.order.domain.model.OrderItem;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;
import java.util.Optional;

@Service
public class OrderApplicationService implements CustomerOrderUseCase, KitchenOrderUseCase {

    private static final int MAX_IDEMPOTENCY_KEY_LENGTH = 128;

    private final OrderRepositoryPort orderRepository;
    private final Clock clock;

    public OrderApplicationService(OrderRepositoryPort orderRepository, Clock clock) {
        this.orderRepository = orderRepository;
        this.clock = clock;
    }

    @Override
    public PlaceOrderResult placeOrder(PlaceOrderCommand command) {
        if (command == null || command.items() == null) {
            throw new InvalidOrderException("Order command and items must not be null");
        }
        List<OrderItem> domainItems = command.items().stream()
                .map(item -> {
                    if (item == null) {
                        throw new InvalidOrderException("Order item must not be null");
                    }
                    return new OrderItem(item.pizzaName(), item.quantity(), item.notes());
                })
                .toList();

        Order candidate = Order.place(
                OrderCode.generate(),
                command.customerName(),
                command.notes(),
                domainItems,
                clock.instant()
        );

        String rawKey = command.idempotencyKey();
        if (rawKey == null) {
            return new PlaceOrderResult(orderRepository.save(candidate), true);
        }

        String normalizedKey = normalizeIdempotencyKey(rawKey);
        String requestHash = OrderRequestHasher.hash(
                candidate.getCustomerName(),
                candidate.getNotes(),
                candidate.getItems()
        );

        Optional<OrderRepositoryPort.StoredIdempotentOrder> existing = orderRepository.findByIdempotencyKey(normalizedKey);
        if (existing.isPresent()) {
            return replayOrConflict(normalizedKey, requestHash, existing.get());
        }

        try {
            Order saved = orderRepository.saveNewIdempotent(candidate, normalizedKey, requestHash);
            return new PlaceOrderResult(saved, true);
        } catch (DuplicateIdempotencyKeyException ex) {
            OrderRepositoryPort.StoredIdempotentOrder stored = orderRepository.findByIdempotencyKey(normalizedKey)
                    .orElseThrow(() -> ex);
            return replayOrConflict(normalizedKey, requestHash, stored);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Order getOrderByCode(OrderCode orderCode) {
        return orderRepository.findByOrderCode(orderCode)
                .orElseThrow(() -> new OrderNotFoundException(orderCode));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Order> getPendingQueue() {
        return orderRepository.findPendingOrdersFifo();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Order> getCurrentInProgressOrder() {
        return orderRepository.findInProgressOrder();
    }

    @Override
    @Transactional
    public Order takeNextOrder() {
        if (orderRepository.existsInProgressOrder()) {
            throw new OrderAlreadyInProgressException();
        }

        Order nextOrder = orderRepository.findNextPendingOrderForUpdate()
                .orElseThrow(() -> orderRepository.existsInProgressOrder()
                        ? new OrderAlreadyInProgressException()
                        : new NoPendingOrdersException());

        nextOrder.startPreparation(clock.instant());
        return orderRepository.save(nextOrder);
    }

    @Override
    @Transactional
    public Order completeOrder(OrderCode orderCode) {
        Order order = orderRepository.findByOrderCodeForUpdate(orderCode)
                .orElseThrow(() -> new OrderNotFoundException(orderCode));
        order.complete(clock.instant());
        return orderRepository.save(order);
    }

    private static String normalizeIdempotencyKey(String rawKey) {
        String trimmed = rawKey.trim();
        if (trimmed.isEmpty()) {
            throw new InvalidOrderException("Idempotency-Key header must not be blank");
        }
        if (trimmed.length() > MAX_IDEMPOTENCY_KEY_LENGTH) {
            throw new InvalidOrderException("Idempotency-Key header must not exceed " + MAX_IDEMPOTENCY_KEY_LENGTH + " characters");
        }
        return trimmed;
    }

    private static PlaceOrderResult replayOrConflict(
            String idempotencyKey,
            String requestHash,
            OrderRepositoryPort.StoredIdempotentOrder stored
    ) {
        if (!stored.requestHash().equals(requestHash)) {
            throw new IdempotencyKeyConflictException(idempotencyKey);
        }
        return new PlaceOrderResult(stored.order(), false);
    }
}
