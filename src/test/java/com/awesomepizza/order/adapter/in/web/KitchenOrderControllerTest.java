package com.awesomepizza.order.adapter.in.web;

import com.awesomepizza.order.application.port.in.KitchenOrderUseCase;
import com.awesomepizza.order.domain.exception.InvalidOrderStateException;
import com.awesomepizza.order.domain.exception.NoPendingOrdersException;
import com.awesomepizza.order.domain.exception.OrderAlreadyInProgressException;
import com.awesomepizza.order.domain.exception.OrderNotFoundException;
import com.awesomepizza.order.domain.model.Order;
import com.awesomepizza.order.domain.model.OrderCode;
import com.awesomepizza.order.domain.model.OrderItem;
import com.awesomepizza.order.domain.model.OrderStatus;
import com.awesomepizza.shared.security.SecurityConfig;
import com.awesomepizza.shared.web.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(KitchenOrderController.class)
@Import({OrderWebMapper.class, GlobalExceptionHandler.class, SecurityConfig.class})
class KitchenOrderControllerTest {

    private static final Instant T0 = Instant.parse("2026-01-01T19:00:00Z");
    private static final Instant T1 = Instant.parse("2026-01-01T19:05:00Z");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private KitchenOrderUseCase kitchenOrderUseCase;

    @Test
    @WithMockUser(roles = "PIZZAIOLO")
    void getPendingQueue_returnsFifoOrders() throws Exception {
        Order first = Order.place(OrderCode.of("AP-FIRST1234567"), "A", null, List.of(new OrderItem("Margherita", 1, null)), T0);
        Order second = Order.place(OrderCode.of("AP-SECOND123456"), "B", null, List.of(new OrderItem("Marinara", 1, null)), T0.plusSeconds(10));
        when(kitchenOrderUseCase.getPendingQueue()).thenReturn(List.of(first, second));

        mockMvc.perform(get("/api/v1/kitchen/orders/queue"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].orderCode").value("AP-FIRST1234567"))
                .andExpect(jsonPath("$[1].orderCode").value("AP-SECOND123456"));
    }

    @Test
    @WithMockUser(roles = "PIZZAIOLO")
    void getCurrentInProgressOrder_returns200WhenPresentOr204WhenEmpty() throws Exception {
        when(kitchenOrderUseCase.getCurrentInProgressOrder()).thenReturn(Optional.empty());
        mockMvc.perform(get("/api/v1/kitchen/orders/current"))
                .andExpect(status().isNoContent());

        Order active = Order.reconstitute(
                OrderCode.of("AP-ACTIVE123456"),
                "Mario",
                null,
                List.of(new OrderItem("Margherita", 1, null)),
                OrderStatus.IN_PROGRESS,
                T0,
                T1,
                null
        );
        when(kitchenOrderUseCase.getCurrentInProgressOrder()).thenReturn(Optional.of(active));
        mockMvc.perform(get("/api/v1/kitchen/orders/current"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderCode").value("AP-ACTIVE123456"))
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));
    }

    @Test
    @WithMockUser(roles = "PIZZAIOLO")
    void takeNextOrder_handlesSuccessEmptyQueueAndConflict() throws Exception {
        Order started = Order.reconstitute(
                OrderCode.of("AP-NEXT12345678"),
                "Mario",
                null,
                List.of(new OrderItem("Margherita", 1, null)),
                OrderStatus.IN_PROGRESS,
                T0,
                T1,
                null
        );
        when(kitchenOrderUseCase.takeNextOrder()).thenReturn(started);

        mockMvc.perform(post("/api/v1/kitchen/orders/next"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderCode").value("AP-NEXT12345678"))
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));

        doThrow(new NoPendingOrdersException()).when(kitchenOrderUseCase).takeNextOrder();
        mockMvc.perform(post("/api/v1/kitchen/orders/next"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.type").value("urn:awesome-pizza:error:no-pending-orders"));

        doThrow(new OrderAlreadyInProgressException()).when(kitchenOrderUseCase).takeNextOrder();
        mockMvc.perform(post("/api/v1/kitchen/orders/next"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("urn:awesome-pizza:error:order-already-in-progress"));
    }

    @Test
    @WithMockUser(roles = "PIZZAIOLO")
    void completeOrder_handlesSuccessNotFoundAndInvalidState() throws Exception {
        OrderCode code = OrderCode.of("AP-ACTIVE123456");
        Order completed = Order.reconstitute(
                code,
                "Mario",
                null,
                List.of(new OrderItem("Margherita", 1, null)),
                OrderStatus.COMPLETED,
                T0,
                T1,
                T1.plusSeconds(60)
        );
        when(kitchenOrderUseCase.completeOrder(code)).thenReturn(completed);

        mockMvc.perform(post("/api/v1/kitchen/orders/AP-ACTIVE123456/complete"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        OrderCode missing = OrderCode.of("AP-MISSING12345");
        when(kitchenOrderUseCase.completeOrder(missing)).thenThrow(new OrderNotFoundException(missing));
        mockMvc.perform(post("/api/v1/kitchen/orders/AP-MISSING12345/complete"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.type").value("urn:awesome-pizza:error:order-not-found"));

        OrderCode pending = OrderCode.of("AP-PENDING12345");
        when(kitchenOrderUseCase.completeOrder(pending))
                .thenThrow(new InvalidOrderStateException(pending, OrderStatus.PENDING, OrderStatus.COMPLETED));
        mockMvc.perform(post("/api/v1/kitchen/orders/AP-PENDING12345/complete"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("urn:awesome-pizza:error:invalid-order-state"))
                .andExpect(jsonPath("$.currentStatus").value("PENDING"))
                .andExpect(jsonPath("$.targetStatus").value("COMPLETED"));
    }

    @Test
    void kitchenEndpoints_rejectUnauthenticatedRequestsWithProblemDetail401() throws Exception {
        mockMvc.perform(get("/api/v1/kitchen/orders/queue"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", containsString("Basic")))
                .andExpect(jsonPath("$.type").value("urn:awesome-pizza:error:unauthorized"));

        mockMvc.perform(post("/api/v1/kitchen/orders/next"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.type").value("urn:awesome-pizza:error:unauthorized"));
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void kitchenEndpoints_rejectUsersWithoutPizzaioloRoleWithProblemDetail403() throws Exception {
        mockMvc.perform(get("/api/v1/kitchen/orders/queue"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.type").value("urn:awesome-pizza:error:forbidden"));

        mockMvc.perform(post("/api/v1/kitchen/orders/next"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.type").value("urn:awesome-pizza:error:forbidden"));
    }

    @Test
    @WithMockUser(roles = "PIZZAIOLO")
    void kitchenEndpoints_returnMethodNotAllowed405AsProblemDetail() throws Exception {
        mockMvc.perform(get("/api/v1/kitchen/orders/next"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }
}
