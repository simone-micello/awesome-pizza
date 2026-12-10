package com.awesomepizza.order.domain.model;

import com.awesomepizza.order.domain.exception.InvalidOrderException;
import com.awesomepizza.order.domain.exception.InvalidOrderStateException;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrderTest {

    private static final Instant T0 = Instant.parse("2026-01-01T18:00:00Z");
    private static final Instant T1 = Instant.parse("2026-01-01T18:05:00Z");
    private static final Instant T2 = Instant.parse("2026-01-01T18:15:00Z");

    @Test
    void place_initializesPendingOrderWithNormalizedFieldsAndImmutableItems() {
        OrderCode code = OrderCode.of("AP-7K9M2P4X8Q3W");
        List<OrderItem> items = List.of(new OrderItem("  Margherita  ", 2, "  extra basil "));

        Order order = Order.place(code, "  Mario  ", "   ", items, T0);

        assertThat(order.getOrderCode()).isEqualTo(code);
        assertThat(order.getCustomerName()).isEqualTo("Mario");
        assertThat(order.getNotes()).isNull();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PENDING);
        assertThat(order.getCreatedAt()).isEqualTo(T0);
        assertThat(order.getStartedAt()).isNull();
        assertThat(order.getCompletedAt()).isNull();
        assertThat(order.getItems()).containsExactly(new OrderItem("Margherita", 2, "extra basil"));
        assertThatThrownBy(() -> order.getItems().add(new OrderItem("Diavola", 1, null)))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void place_rejectsInvalidItemsAndBounds() {
        OrderCode code = OrderCode.generate();
        assertThatThrownBy(() -> Order.place(code, "Mario", null, List.of(), T0))
                .isInstanceOf(InvalidOrderException.class);
        assertThatThrownBy(() -> Order.place(code, "Mario", null, Collections.singletonList(null), T0))
                .isInstanceOf(InvalidOrderException.class);

        List<OrderItem> tooMany = Collections.nCopies(21, new OrderItem("Margherita", 1, null));
        assertThatThrownBy(() -> Order.place(code, "Mario", null, tooMany, T0))
                .isInstanceOf(InvalidOrderException.class);

        assertThatThrownBy(() -> new OrderItem("  ", 1, null))
                .isInstanceOf(InvalidOrderException.class);
        assertThatThrownBy(() -> new OrderItem("Margherita", 0, null))
                .isInstanceOf(InvalidOrderException.class);
        assertThatThrownBy(() -> new OrderItem("Margherita", 51, null))
                .isInstanceOf(InvalidOrderException.class);
    }

    @Test
    void stateMachine_allowsPendingToInProgressToCompleted() {
        Order order = createPendingOrder();

        order.startPreparation(T1);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.IN_PROGRESS);
        assertThat(order.getStartedAt()).isEqualTo(T1);
        assertThat(order.getCompletedAt()).isNull();

        order.complete(T2);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.COMPLETED);
        assertThat(order.getStartedAt()).isEqualTo(T1);
        assertThat(order.getCompletedAt()).isEqualTo(T2);
    }

    @Test
    void stateMachine_rejectsInvalidTransitions() {
        Order pending = createPendingOrder();
        assertThatThrownBy(() -> pending.complete(T1))
                .isInstanceOf(InvalidOrderStateException.class)
                .satisfies(ex -> {
                    InvalidOrderStateException stateEx = (InvalidOrderStateException) ex;
                    assertThat(stateEx.getCurrentStatus()).isEqualTo(OrderStatus.PENDING);
                    assertThat(stateEx.getTargetStatus()).isEqualTo(OrderStatus.COMPLETED);
                });

        pending.startPreparation(T1);
        assertThatThrownBy(() -> pending.startPreparation(T2))
                .isInstanceOf(InvalidOrderStateException.class)
                .satisfies(ex -> {
                    InvalidOrderStateException stateEx = (InvalidOrderStateException) ex;
                    assertThat(stateEx.getCurrentStatus()).isEqualTo(OrderStatus.IN_PROGRESS);
                    assertThat(stateEx.getTargetStatus()).isEqualTo(OrderStatus.IN_PROGRESS);
                });

        pending.complete(T2);
        assertThatThrownBy(() -> pending.startPreparation(T2.plusSeconds(10)))
                .isInstanceOf(InvalidOrderStateException.class)
                .satisfies(ex -> {
                    InvalidOrderStateException stateEx = (InvalidOrderStateException) ex;
                    assertThat(stateEx.getCurrentStatus()).isEqualTo(OrderStatus.COMPLETED);
                    assertThat(stateEx.getTargetStatus()).isEqualTo(OrderStatus.IN_PROGRESS);
                });

        assertThatThrownBy(() -> pending.complete(T2.plusSeconds(10)))
                .isInstanceOf(InvalidOrderStateException.class)
                .satisfies(ex -> {
                    InvalidOrderStateException stateEx = (InvalidOrderStateException) ex;
                    assertThat(stateEx.getCurrentStatus()).isEqualTo(OrderStatus.COMPLETED);
                    assertThat(stateEx.getTargetStatus()).isEqualTo(OrderStatus.COMPLETED);
                });
    }

    private static Order createPendingOrder() {
        return Order.place(
                OrderCode.of("AP-7K9M2P4X8Q3W"),
                "Mario",
                null,
                List.of(new OrderItem("Margherita", 1, null)),
                T0
        );
    }
}
