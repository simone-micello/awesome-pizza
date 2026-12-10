package com.awesomepizza.order;

import com.awesomepizza.order.adapter.in.web.dto.CreateOrderRequest;
import com.awesomepizza.order.adapter.in.web.dto.OrderItemRequest;
import com.awesomepizza.order.adapter.in.web.dto.OrderResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrderConcurrencyIntegrationTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private JsonMapper jsonMapper;

    @Test
    void concurrentTakeNextOrder_withMultiplePendingOrders_allowsStrictlyOneInProgressAndPreservesFifo() throws Exception {
        List<OrderResponse> placed = new ArrayList<>();
        for (int i = 1; i <= 5; i++) {
            placed.add(placeOrder("Customer-" + i));
        }

        List<ResponseEntity<String>> responses = fireConcurrentRequests(
                10,
                () -> kitchenRestClient.post()
                        .uri("/api/v1/kitchen/orders/next")
                        .retrieve()
                        .toEntity(String.class)
        );

        List<ResponseEntity<String>> successes = responses.stream()
                .filter(r -> r.getStatusCode().equals(HttpStatus.OK))
                .toList();
        List<ResponseEntity<String>> conflicts = responses.stream()
                .filter(r -> r.getStatusCode().equals(HttpStatus.CONFLICT))
                .toList();

        assertThat(successes).hasSize(1);
        assertThat(conflicts).hasSize(9);
        OrderResponse winner = jsonMapper.readValue(successes.getFirst().getBody(), OrderResponse.class);
        assertThat(winner.orderCode()).isEqualTo(placed.getFirst().orderCode());

        Integer inProgressCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM orders WHERE status = 'IN_PROGRESS'",
                Integer.class
        );
        Integer pendingCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM orders WHERE status = 'PENDING'",
                Integer.class
        );
        assertThat(inProgressCount).isEqualTo(1);
        assertThat(pendingCount).isEqualTo(4);
    }

    @Test
    void concurrentTakeNextOrder_withSinglePendingOrder_allowsStrictlyOneSuccess() throws Exception {
        OrderResponse onlyOrder = placeOrder("Solo");

        List<ResponseEntity<String>> responses = fireConcurrentRequests(
                5,
                () -> kitchenRestClient.post()
                        .uri("/api/v1/kitchen/orders/next")
                        .retrieve()
                        .toEntity(String.class)
        );

        List<ResponseEntity<String>> successes = responses.stream()
                .filter(r -> r.getStatusCode().equals(HttpStatus.OK))
                .toList();
        long conflictOrNotFoundCount = responses.stream()
                .filter(r -> r.getStatusCode().equals(HttpStatus.CONFLICT) || r.getStatusCode().equals(HttpStatus.NOT_FOUND))
                .count();

        assertThat(successes).hasSize(1);
        assertThat(conflictOrNotFoundCount).isEqualTo(4);
        OrderResponse winner = jsonMapper.readValue(successes.getFirst().getBody(), OrderResponse.class);
        assertThat(winner.orderCode()).isEqualTo(onlyOrder.orderCode());

        Integer inProgressCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM orders WHERE status = 'IN_PROGRESS'",
                Integer.class
        );
        assertThat(inProgressCount).isEqualTo(1);
    }

    @Test
    void postgresPartialUniqueIndex_rejectsSecondInProgressOrderEvenDirectlyInSql() {
        Instant now = Instant.now();
        jdbcTemplate.update(
                "INSERT INTO orders (order_code, customer_name, status, version, created_at, started_at) VALUES (?, ?, 'IN_PROGRESS', 0, ?, ?)",
                "AP-DIRECT000001", "First", java.sql.Timestamp.from(now), java.sql.Timestamp.from(now)
        );

        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO orders (order_code, customer_name, status, version, created_at, started_at) VALUES (?, ?, 'IN_PROGRESS', 0, ?, ?)",
                "AP-DIRECT000002", "Second", java.sql.Timestamp.from(now), java.sql.Timestamp.from(now)
        ))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uq_orders_single_in_progress");
    }

    @Test
    void concurrentCompleteOrder_allowsStrictlyOneSuccessAndRejectsDuplicatesWithConflict() throws Exception {
        OrderResponse placed = placeOrder("Mario");
        ResponseEntity<OrderResponse> taken = kitchenRestClient.post()
                .uri("/api/v1/kitchen/orders/next")
                .retrieve()
                .toEntity(OrderResponse.class);
        assertThat(taken.getStatusCode()).isEqualTo(HttpStatus.OK);

        List<ResponseEntity<String>> responses = fireConcurrentRequests(
                5,
                () -> kitchenRestClient.post()
                        .uri("/api/v1/kitchen/orders/{code}/complete", placed.orderCode())
                        .retrieve()
                        .toEntity(String.class)
        );

        long okCount = responses.stream().filter(r -> r.getStatusCode().equals(HttpStatus.OK)).count();
        long conflictCount = responses.stream().filter(r -> r.getStatusCode().equals(HttpStatus.CONFLICT)).count();

        assertThat(okCount).isEqualTo(1);
        assertThat(conflictCount).isEqualTo(4);

        String finalStatus = jdbcTemplate.queryForObject(
                "SELECT status FROM orders WHERE order_code = ?",
                String.class,
                placed.orderCode()
        );
        assertThat(finalStatus).isEqualTo("COMPLETED");
    }

    @Test
    void concurrentPlaceOrder_withSameIdempotencyKey_createsStrictlyOneOrderAndReplaysSameCode() throws Exception {
        CreateOrderRequest request = new CreateOrderRequest(
                "Elena",
                "Extra oregano",
                List.of(new OrderItemRequest("Marinara", 2, null))
        );

        List<ResponseEntity<String>> responses = fireConcurrentRequests(
                5,
                () -> restClient.post()
                        .uri("/api/v1/orders")
                        .header("Idempotency-Key", "concurrent-idem-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(request)
                        .retrieve()
                        .toEntity(String.class)
        );

        long createdCount = responses.stream().filter(r -> r.getStatusCode().equals(HttpStatus.CREATED)).count();
        long okCount = responses.stream().filter(r -> r.getStatusCode().equals(HttpStatus.OK)).count();

        assertThat(createdCount).isEqualTo(1);
        assertThat(okCount).isEqualTo(4);

        List<String> returnedCodes = new ArrayList<>();
        for (ResponseEntity<String> response : responses) {
            OrderResponse parsed = jsonMapper.readValue(response.getBody(), OrderResponse.class);
            returnedCodes.add(parsed.orderCode());
        }
        assertThat(returnedCodes).hasSize(5);
        assertThat(returnedCodes.stream().distinct().count()).isEqualTo(1);

        Integer orderCount = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM orders", Integer.class);
        assertThat(orderCount).isEqualTo(1);
    }

    private OrderResponse placeOrder(String customerName) {
        CreateOrderRequest request = new CreateOrderRequest(
                customerName,
                null,
                List.of(new OrderItemRequest("Margherita", 1, null))
        );
        ResponseEntity<OrderResponse> response = restClient.post()
                .uri("/api/v1/orders")
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .toEntity(OrderResponse.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return response.getBody();
    }

    private <T> List<T> fireConcurrentRequests(int threadCount, Callable<T> task) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch ready = new CountDownLatch(threadCount);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<T>> futures = new ArrayList<>();
            for (int i = 0; i < threadCount; i++) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    start.await(5, TimeUnit.SECONDS);
                    return task.call();
                }));
            }
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            List<T> results = new ArrayList<>(threadCount);
            for (Future<T> future : futures) {
                results.add(future.get(15, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            executor.shutdownNow();
            executor.awaitTermination(5, TimeUnit.SECONDS);
        }
    }
}
