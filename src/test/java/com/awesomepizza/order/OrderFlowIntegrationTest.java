package com.awesomepizza.order;

import com.awesomepizza.order.adapter.in.web.dto.CreateOrderRequest;
import com.awesomepizza.order.adapter.in.web.dto.OrderItemRequest;
import com.awesomepizza.order.adapter.in.web.dto.OrderResponse;
import com.awesomepizza.order.domain.model.OrderStatus;
import org.junit.jupiter.api.Test;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class OrderFlowIntegrationTest extends AbstractPostgresIntegrationTest {

    @Test
    void fullOrderLifecycle_enforcesFifoStateMachineAndTracking() {
        ResponseEntity<OrderResponse> initialCurrent = kitchenRestClient.get()
                .uri("/api/v1/kitchen/orders/current")
                .retrieve()
                .toEntity(OrderResponse.class);
        assertThat(initialCurrent.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        OrderResponse first = placeOrder("Alice", "Margherita", 1);
        OrderResponse second = placeOrder("Bob", "Diavola", 2);
        OrderResponse third = placeOrder("Carla", "Capricciosa", 1);

        assertThat(first.status()).isEqualTo(OrderStatus.PENDING);
        assertThat(first.orderCode()).startsWith("AP-");

        ResponseEntity<List<OrderResponse>> queueResponse = kitchenRestClient.get()
                .uri("/api/v1/kitchen/orders/queue")
                .retrieve()
                .toEntity(new ParameterizedTypeReference<>() {});
        assertThat(queueResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(queueResponse.getBody())
                .extracting(OrderResponse::orderCode)
                .containsExactly(first.orderCode(), second.orderCode(), third.orderCode());

        // Pizzaiolo takes the first order in FIFO order.
        ResponseEntity<OrderResponse> startedFirst = kitchenRestClient.post()
                .uri("/api/v1/kitchen/orders/next")
                .retrieve()
                .toEntity(OrderResponse.class);
        assertThat(startedFirst.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(startedFirst.getBody()).isNotNull();
        assertThat(startedFirst.getBody().orderCode()).isEqualTo(first.orderCode());
        assertThat(startedFirst.getBody().status()).isEqualTo(OrderStatus.IN_PROGRESS);
        assertThat(startedFirst.getBody().startedAt()).isNotNull();

        // Attempting to take another order while one is IN_PROGRESS returns 409 Conflict.
        ResponseEntity<ProblemDetail> takeConflict = kitchenRestClient.post()
                .uri("/api/v1/kitchen/orders/next")
                .retrieve()
                .toEntity(ProblemDetail.class);
        assertThat(takeConflict.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        // Attempting to complete a PENDING order directly fails with 409 Conflict.
        ResponseEntity<ProblemDetail> completePendingConflict = kitchenRestClient.post()
                .uri("/api/v1/kitchen/orders/{code}/complete", second.orderCode())
                .retrieve()
                .toEntity(ProblemDetail.class);
        assertThat(completePendingConflict.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        // Complete the first order.
        ResponseEntity<OrderResponse> completedFirst = kitchenRestClient.post()
                .uri("/api/v1/kitchen/orders/{code}/complete", first.orderCode())
                .retrieve()
                .toEntity(OrderResponse.class);
        assertThat(completedFirst.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(completedFirst.getBody()).isNotNull();
        assertThat(completedFirst.getBody().status()).isEqualTo(OrderStatus.COMPLETED);
        assertThat(completedFirst.getBody().completedAt()).isNotNull();

        // Re-completing an already COMPLETED order fails with 409 Conflict.
        ResponseEntity<ProblemDetail> recompleteConflict = kitchenRestClient.post()
                .uri("/api/v1/kitchen/orders/{code}/complete", first.orderCode())
                .retrieve()
                .toEntity(ProblemDetail.class);
        assertThat(recompleteConflict.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        // Now the pizzaiolo can take the second order.
        ResponseEntity<OrderResponse> startedSecond = kitchenRestClient.post()
                .uri("/api/v1/kitchen/orders/next")
                .retrieve()
                .toEntity(OrderResponse.class);
        assertThat(startedSecond.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(startedSecond.getBody()).isNotNull();
        assertThat(startedSecond.getBody().orderCode()).isEqualTo(second.orderCode());

        // Customer tracks both orders by code.
        ResponseEntity<OrderResponse> trackedFirst = restClient.get()
                .uri("/api/v1/orders/{code}", first.orderCode())
                .retrieve()
                .toEntity(OrderResponse.class);
        assertThat(trackedFirst.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(trackedFirst.getBody()).isNotNull();
        assertThat(trackedFirst.getBody().status()).isEqualTo(OrderStatus.COMPLETED);

        ResponseEntity<OrderResponse> trackedSecond = restClient.get()
                .uri("/api/v1/orders/{code}", second.orderCode())
                .retrieve()
                .toEntity(OrderResponse.class);
        assertThat(trackedSecond.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(trackedSecond.getBody()).isNotNull();
        assertThat(trackedSecond.getBody().status()).isEqualTo(OrderStatus.IN_PROGRESS);
    }

    @Test
    void openApiDocsAndActuatorHealth_arePubliclyAccessible() {
        ResponseEntity<String> docs = restClient.get()
                .uri("/v3/api-docs")
                .retrieve()
                .toEntity(String.class);
        assertThat(docs.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(docs.getBody()).contains("Awesome Pizza API");

        ResponseEntity<String> health = restClient.get()
                .uri("/actuator/health")
                .retrieve()
                .toEntity(String.class);
        assertThat(health.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(health.getBody()).contains("\"status\":\"UP\"");
    }

    @Test
    void kitchenEndpoints_requireValidPizzaioloCredentials() {
        ResponseEntity<ProblemDetail> unauthenticatedQueue = restClient.get()
                .uri("/api/v1/kitchen/orders/queue")
                .retrieve()
                .toEntity(ProblemDetail.class);
        assertThat(unauthenticatedQueue.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(unauthenticatedQueue.getBody()).isNotNull();
        assertThat(unauthenticatedQueue.getBody().getType().toString()).isEqualTo("urn:awesome-pizza:error:unauthorized");

        ResponseEntity<ProblemDetail> unauthenticatedNext = restClient.post()
                .uri("/api/v1/kitchen/orders/next")
                .retrieve()
                .toEntity(ProblemDetail.class);
        assertThat(unauthenticatedNext.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);

        ResponseEntity<ProblemDetail> wrongPassword = kitchenRestClientWith("wrong-password")
                .get()
                .uri("/api/v1/kitchen/orders/queue")
                .retrieve()
                .toEntity(ProblemDetail.class);
        assertThat(wrongPassword.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void idempotencyKey_replaysMatchingPayloadAndRejectsDifferentPayload() {
        CreateOrderRequest request = new CreateOrderRequest(
                "Marco",
                "No olives",
                List.of(new OrderItemRequest("Margherita", 2, null))
        );

        ResponseEntity<OrderResponse> first = restClient.post()
                .uri("/api/v1/orders")
                .header("Idempotency-Key", "order-e2e-001")
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .toEntity(OrderResponse.class);
        assertThat(first.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(first.getBody()).isNotNull();

        ResponseEntity<OrderResponse> replay = restClient.post()
                .uri("/api/v1/orders")
                .header("Idempotency-Key", "order-e2e-001")
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .toEntity(OrderResponse.class);
        assertThat(replay.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(replay.getBody()).isNotNull();
        assertThat(replay.getBody().orderCode()).isEqualTo(first.getBody().orderCode());

        CreateOrderRequest differentPayload = new CreateOrderRequest(
                "Marco",
                "No olives",
                List.of(new OrderItemRequest("Diavola", 1, null))
        );
        ResponseEntity<ProblemDetail> conflict = restClient.post()
                .uri("/api/v1/orders")
                .header("Idempotency-Key", "order-e2e-001")
                .contentType(MediaType.APPLICATION_JSON)
                .body(differentPayload)
                .retrieve()
                .toEntity(ProblemDetail.class);
        assertThat(conflict.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(conflict.getBody()).isNotNull();
        assertThat(conflict.getBody().getType().toString()).isEqualTo("urn:awesome-pizza:error:idempotency-key-conflict");

        ResponseEntity<ProblemDetail> blankKey = restClient.post()
                .uri("/api/v1/orders")
                .header("Idempotency-Key", "   ")
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .toEntity(ProblemDetail.class);
        assertThat(blankKey.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        Integer totalOrders = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM orders", Integer.class);
        assertThat(totalOrders).isEqualTo(1);
    }

    private org.springframework.web.client.RestClient kitchenRestClientWith(String password) {
        return org.springframework.web.client.RestClient.builder()
                .baseUrl("http://localhost:" + port)
                .defaultHeaders(h -> h.setBasicAuth("pizzaiolo", password))
                .defaultStatusHandler(org.springframework.http.HttpStatusCode::isError, (req, res) -> {
                })
                .build();
    }

    private OrderResponse placeOrder(String customerName, String pizzaName, int quantity) {
        CreateOrderRequest request = new CreateOrderRequest(
                customerName,
                null,
                List.of(new OrderItemRequest(pizzaName, quantity, null))
        );
        ResponseEntity<OrderResponse> response = restClient.post()
                .uri("/api/v1/orders")
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .toEntity(OrderResponse.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getHeaders().getLocation()).isNotNull();
        return response.getBody();
    }
}
