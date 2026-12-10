package com.awesomepizza.order.adapter.in.web;

import com.awesomepizza.order.application.port.in.CustomerOrderUseCase;
import com.awesomepizza.order.application.port.in.PlaceOrderResult;
import com.awesomepizza.order.domain.exception.IdempotencyKeyConflictException;
import com.awesomepizza.order.domain.exception.OrderNotFoundException;
import com.awesomepizza.order.domain.model.Order;
import com.awesomepizza.order.domain.model.OrderCode;
import com.awesomepizza.order.domain.model.OrderItem;
import com.awesomepizza.shared.security.SecurityConfig;
import com.awesomepizza.shared.web.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CustomerOrderController.class)
@Import({OrderWebMapper.class, GlobalExceptionHandler.class, SecurityConfig.class})
class CustomerOrderControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CustomerOrderUseCase customerOrderUseCase;

    @Test
    void placeOrder_returnsCreatedWithLocationAndBody() throws Exception {
        OrderCode code = OrderCode.of("AP-7K9M2P4X8Q3W");
        Order created = Order.place(
                code,
                "Giulia",
                "Leave at reception",
                List.of(new OrderItem("Diavola", 2, "Well done")),
                Instant.parse("2026-01-01T19:30:00Z")
        );
        when(customerOrderUseCase.placeOrder(any())).thenReturn(new PlaceOrderResult(created, true));

        String payload = """
                {
                  "customerName": "Giulia",
                  "notes": "Leave at reception",
                  "items": [
                    {
                      "pizzaName": "Diavola",
                      "quantity": 2,
                      "notes": "Well done"
                    }
                  ]
                }
                """;

        mockMvc.perform(post("/api/v1/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/api/v1/orders/AP-7K9M2P4X8Q3W"))
                .andExpect(jsonPath("$.orderCode").value("AP-7K9M2P4X8Q3W"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.items[0].pizzaName").value("Diavola"))
                .andExpect(jsonPath("$.items[0].quantity").value(2));
    }

    @Test
    void placeOrder_returnsOkOnIdempotentReplayAndConflict409OnPayloadMismatch() throws Exception {
        OrderCode code = OrderCode.of("AP-7K9M2P4X8Q3W");
        Order existing = Order.place(
                code,
                "Giulia",
                null,
                List.of(new OrderItem("Margherita", 1, null)),
                Instant.parse("2026-01-01T19:30:00Z")
        );
        String payload = """
                {
                  "customerName": "Giulia",
                  "items": [
                    {
                      "pizzaName": "Margherita",
                      "quantity": 1
                    }
                  ]
                }
                """;

        when(customerOrderUseCase.placeOrder(any())).thenReturn(new PlaceOrderResult(existing, false));
        mockMvc.perform(post("/api/v1/orders")
                        .header("Idempotency-Key", "req-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(header().string("Location", "http://localhost/api/v1/orders/AP-7K9M2P4X8Q3W"))
                .andExpect(jsonPath("$.orderCode").value("AP-7K9M2P4X8Q3W"));

        when(customerOrderUseCase.placeOrder(any())).thenThrow(new IdempotencyKeyConflictException("req-001"));
        mockMvc.perform(post("/api/v1/orders")
                        .header("Idempotency-Key", "req-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("urn:awesome-pizza:error:idempotency-key-conflict"))
                .andExpect(jsonPath("$.idempotencyKey").value("req-001"));
    }

    @Test
    void placeOrder_returnsProblemDetailWhenValidationFails() throws Exception {
        String invalidPayload = """
                {
                  "customerName": "Giulia",
                  "items": []
                }
                """;

        mockMvc.perform(post("/api/v1/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidPayload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("urn:awesome-pizza:error:validation-error"))
                .andExpect(jsonPath("$.title").value("Validation failed"))
                .andExpect(jsonPath("$.fieldErrors.items").exists());
    }

    @Test
    void placeOrder_returnsProblemDetail400WhenItemsContainNull() throws Exception {
        String payloadWithNullItem = """
                {
                  "customerName": "Giulia",
                  "items": [null]
                }
                """;

        mockMvc.perform(post("/api/v1/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payloadWithNullItem))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("urn:awesome-pizza:error:validation-error"))
                .andExpect(jsonPath("$.fieldErrors['items[0]']").exists());
    }

    @Test
    void standardMvcErrors_returnExpected4xxProblemDetailInsteadOf500() throws Exception {
        mockMvc.perform(post("/api/v1/orders")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("hello"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        mockMvc.perform(get("/api/v1/orders/AP-123/extra"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        mockMvc.perform(post("/api/v1/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("urn:awesome-pizza:error:malformed-request"));
    }

    @Test
    void getOrder_returnsOrderOrProblemDetail404() throws Exception {
        OrderCode code = OrderCode.of("AP-7K9M2P4X8Q3W");
        Order existing = Order.place(
                code,
                "Luca",
                null,
                List.of(new OrderItem("Margherita", 1, null)),
                Instant.parse("2026-01-01T19:30:00Z")
        );
        when(customerOrderUseCase.getOrderByCode(code)).thenReturn(existing);

        mockMvc.perform(get("/api/v1/orders/ap-7k9m2p4x8q3w"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderCode").value("AP-7K9M2P4X8Q3W"))
                .andExpect(jsonPath("$.status").value("PENDING"));

        OrderCode missing = OrderCode.of("AP-UNKNOWN12345");
        when(customerOrderUseCase.getOrderByCode(missing)).thenThrow(new OrderNotFoundException(missing));

        mockMvc.perform(get("/api/v1/orders/AP-UNKNOWN12345"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.type").value("urn:awesome-pizza:error:order-not-found"))
                .andExpect(jsonPath("$.orderCode").value("AP-UNKNOWN12345"));
    }
}
