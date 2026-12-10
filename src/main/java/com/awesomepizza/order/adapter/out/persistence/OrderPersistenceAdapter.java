package com.awesomepizza.order.adapter.out.persistence;

import com.awesomepizza.order.application.port.out.DuplicateIdempotencyKeyException;
import com.awesomepizza.order.application.port.out.OrderRepositoryPort;
import com.awesomepizza.order.domain.exception.OrderAlreadyInProgressException;
import com.awesomepizza.order.domain.model.Order;
import com.awesomepizza.order.domain.model.OrderCode;
import com.awesomepizza.order.domain.model.OrderStatus;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

@Component
public class OrderPersistenceAdapter implements OrderRepositoryPort {

    private static final String SINGLE_IN_PROGRESS_INDEX = "uq_orders_single_in_progress";
    private static final String IDEMPOTENCY_KEY_INDEX = "uq_orders_idempotency_key";
    private static final String POSTGRES_UNIQUE_VIOLATION_SQL_STATE = "23505";

    private final SpringDataOrderRepository jpaRepository;
    private final OrderPersistenceMapper mapper;

    public OrderPersistenceAdapter(SpringDataOrderRepository jpaRepository, OrderPersistenceMapper mapper) {
        this.jpaRepository = jpaRepository;
        this.mapper = mapper;
    }

    @Override
    @Transactional
    public Order save(Order order) {
        OrderJpaEntity entity = jpaRepository.findByOrderCode(order.getOrderCode().value())
                .map(existing -> {
                    mapper.updateJpaEntity(existing, order);
                    return existing;
                })
                .orElseGet(() -> mapper.toNewJpaEntity(order));

        try {
            OrderJpaEntity saved = jpaRepository.saveAndFlush(entity);
            return mapper.toDomain(saved);
        } catch (DataIntegrityViolationException ex) {
            if (isConstraintViolation(ex, SINGLE_IN_PROGRESS_INDEX)) {
                throw new OrderAlreadyInProgressException();
            }
            throw ex;
        }
    }

    @Override
    @Transactional
    public Order saveNewIdempotent(Order order, String idempotencyKey, String requestHash) {
        OrderJpaEntity entity = mapper.toNewJpaEntity(order, idempotencyKey, requestHash);
        try {
            OrderJpaEntity saved = jpaRepository.saveAndFlush(entity);
            return mapper.toDomain(saved);
        } catch (DataIntegrityViolationException ex) {
            if (isConstraintViolation(ex, IDEMPOTENCY_KEY_INDEX)) {
                throw new DuplicateIdempotencyKeyException(idempotencyKey, ex);
            }
            throw ex;
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<StoredIdempotentOrder> findByIdempotencyKey(String idempotencyKey) {
        return jpaRepository.findByIdempotencyKey(idempotencyKey)
                .map(entity -> new StoredIdempotentOrder(mapper.toDomain(entity), entity.getRequestHash()));
    }

    @Override
    public Optional<Order> findByOrderCode(OrderCode orderCode) {
        return jpaRepository.findByOrderCode(orderCode.value())
                .map(mapper::toDomain);
    }

    @Override
    public Optional<Order> findByOrderCodeForUpdate(OrderCode orderCode) {
        return jpaRepository.findByOrderCodeForUpdate(orderCode.value())
                .map(mapper::toDomain);
    }

    @Override
    public List<Order> findPendingOrdersFifo() {
        return jpaRepository.findByStatusOrderByCreatedAtAscIdAsc(OrderStatus.PENDING).stream()
                .map(mapper::toDomain)
                .toList();
    }

    @Override
    public Optional<Order> findInProgressOrder() {
        return jpaRepository.findFirstByStatus(OrderStatus.IN_PROGRESS)
                .map(mapper::toDomain);
    }

    @Override
    public boolean existsInProgressOrder() {
        return jpaRepository.existsByStatus(OrderStatus.IN_PROGRESS);
    }

    @Override
    public Optional<Order> findNextPendingOrderForUpdate() {
        return jpaRepository.findNextPendingOrderForUpdate()
                .map(mapper::toDomain);
    }

    private static boolean isConstraintViolation(Throwable throwable, String constraintName) {
        Throwable current = throwable;
        while (current != null) {
            if (current instanceof ConstraintViolationException cve
                    && constraintName.equalsIgnoreCase(cve.getConstraintName())) {
                return true;
            }
            if (current instanceof SQLException sqlEx
                    && POSTGRES_UNIQUE_VIOLATION_SQL_STATE.equals(sqlEx.getSQLState())
                    && sqlEx.getMessage() != null
                    && sqlEx.getMessage().contains(constraintName)) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }
}
