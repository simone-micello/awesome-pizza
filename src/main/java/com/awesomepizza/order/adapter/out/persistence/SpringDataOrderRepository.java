package com.awesomepizza.order.adapter.out.persistence;

import com.awesomepizza.order.domain.model.OrderStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface SpringDataOrderRepository extends JpaRepository<OrderJpaEntity, Long> {

    @EntityGraph(attributePaths = "items")
    Optional<OrderJpaEntity> findByOrderCode(String orderCode);

    @EntityGraph(attributePaths = "items")
    Optional<OrderJpaEntity> findByIdempotencyKey(String idempotencyKey);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM OrderJpaEntity o WHERE o.orderCode = :orderCode")
    Optional<OrderJpaEntity> findByOrderCodeForUpdate(@Param("orderCode") String orderCode);

    @EntityGraph(attributePaths = "items")
    List<OrderJpaEntity> findByStatusOrderByCreatedAtAscIdAsc(OrderStatus status);

    @EntityGraph(attributePaths = "items")
    Optional<OrderJpaEntity> findFirstByStatus(OrderStatus status);

    boolean existsByStatus(OrderStatus status);

    @Query(
            value = "SELECT * FROM orders WHERE status = 'PENDING' ORDER BY created_at ASC, id ASC LIMIT 1 FOR UPDATE",
            nativeQuery = true
    )
    Optional<OrderJpaEntity> findNextPendingOrderForUpdate();
}
