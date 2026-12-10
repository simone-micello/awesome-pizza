package com.awesomepizza.order.application.service;

import com.awesomepizza.order.application.port.in.PlaceOrderCommand;
import com.awesomepizza.order.application.port.in.PlaceOrderResult;
import com.awesomepizza.order.application.port.out.DuplicateIdempotencyKeyException;
import com.awesomepizza.order.application.port.out.OrderRepositoryPort;
import com.awesomepizza.order.domain.exception.IdempotencyKeyConflictException;
import com.awesomepizza.order.domain.exception.InvalidOrderException;
import com.awesomepizza.order.domain.exception.InvalidOrderStateException;
import com.awesomepizza.order.domain.exception.NoPendingOrdersException;
import com.awesomepizza.order.domain.exception.OrderAlreadyInProgressException;
import com.awesomepizza.order.domain.exception.OrderNotFoundException;
import com.awesomepizza.order.domain.model.Order;
import com.awesomepizza.order.domain.model.OrderCode;
import com.awesomepizza.order.domain.model.OrderItem;
import com.awesomepizza.order.domain.model.OrderStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderApplicationServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-01-01T19:00:00Z");

    @Mock
    private OrderRepositoryPort orderRepository;

    private OrderApplicationService service;

    @BeforeEach
    void setUp() {
        service = new OrderApplicationService(orderRepository, Clock.fixed(FIXED_NOW, ZoneOffset.UTC));
    }

    @Test
    void placeOrder_createsPendingOrderWithGeneratedCodeAndSavesIt() {
        PlaceOrderCommand command = new PlaceOrderCommand(
                "Mario",
                "Ring bell twice",
                List.of(new PlaceOrderCommand.OrderItemCommand("Margherita", 2, "Extra mozzarella"))
        );
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

        PlaceOrderResult result = service.placeOrder(command);

        assertThat(result.created()).isTrue();
        Order order = result.order();
        assertThat(order.getOrderCode().value()).startsWith("AP-");
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PENDING);
        assertThat(order.getCreatedAt()).isEqualTo(FIXED_NOW);
        assertThat(order.getItems()).containsExactly(new OrderItem("Margherita", 2, "Extra mozzarella"));
        verify(orderRepository).save(any(Order.class));
    }

    @Test
    void placeOrder_withNewIdempotencyKey_savesIdempotentlyAndReturnsCreatedTrue() {
        PlaceOrderCommand command = new PlaceOrderCommand(
                "Mario",
                "Ring bell",
                List.of(new PlaceOrderCommand.OrderItemCommand("Margherita", 1, null)),
                "  key-123  "
        );
        when(orderRepository.findByIdempotencyKey("key-123")).thenReturn(Optional.empty());
        when(orderRepository.saveNewIdempotent(any(Order.class), org.mockito.ArgumentMatchers.eq("key-123"), any(String.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        PlaceOrderResult result = service.placeOrder(command);

        assertThat(result.created()).isTrue();
        assertThat(result.order().getOrderCode().value()).startsWith("AP-");
        verify(orderRepository, never()).save(any());
    }

    @Test
    void placeOrder_withExistingIdempotencyKeyAndMatchingPayload_replaysExistingOrder() {
        Order existing = pendingOrder(OrderCode.of("AP-EXISTING1234"));
        String expectedHash = OrderRequestHasher.hash(
                existing.getCustomerName(),
                existing.getNotes(),
                existing.getItems()
        );
        when(orderRepository.findByIdempotencyKey("key-123"))
                .thenReturn(Optional.of(new OrderRepositoryPort.StoredIdempotentOrder(existing, expectedHash)));

        PlaceOrderCommand replay = new PlaceOrderCommand(
                "Mario",
                null,
                List.of(new PlaceOrderCommand.OrderItemCommand("Margherita", 1, null)),
                "key-123"
        );

        PlaceOrderResult result = service.placeOrder(replay);

        assertThat(result.created()).isFalse();
        assertThat(result.order()).isSameAs(existing);
        verify(orderRepository, never()).saveNewIdempotent(any(), any(), any());
    }

    @Test
    void placeOrder_withExistingIdempotencyKeyAndDifferentPayload_throwsConflict() {
        Order existing = pendingOrder(OrderCode.of("AP-EXISTING1234"));
        String existingHash = OrderRequestHasher.hash(
                existing.getCustomerName(),
                existing.getNotes(),
                existing.getItems()
        );
        when(orderRepository.findByIdempotencyKey("key-123"))
                .thenReturn(Optional.of(new OrderRepositoryPort.StoredIdempotentOrder(existing, existingHash)));

        PlaceOrderCommand modified = new PlaceOrderCommand(
                "Mario",
                null,
                List.of(new PlaceOrderCommand.OrderItemCommand("Diavola", 2, null)),
                "key-123"
        );

        assertThatThrownBy(() -> service.placeOrder(modified))
                .isInstanceOf(IdempotencyKeyConflictException.class);
    }

    @Test
    void placeOrder_whenConcurrentInsertHitsUniqueConstraint_replaysOrConflicts() {
        Order winner = pendingOrder(OrderCode.of("AP-WINNER123456"));
        String winnerHash = OrderRequestHasher.hash(
                winner.getCustomerName(),
                winner.getNotes(),
                winner.getItems()
        );

        when(orderRepository.findByIdempotencyKey("race-key"))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(new OrderRepositoryPort.StoredIdempotentOrder(winner, winnerHash)));
        when(orderRepository.saveNewIdempotent(any(Order.class), org.mockito.ArgumentMatchers.eq("race-key"), any(String.class)))
                .thenThrow(new DuplicateIdempotencyKeyException("race-key", new RuntimeException("23505")));

        PlaceOrderCommand samePayload = new PlaceOrderCommand(
                "Mario",
                null,
                List.of(new PlaceOrderCommand.OrderItemCommand("Margherita", 1, null)),
                "race-key"
        );
        PlaceOrderResult replayed = service.placeOrder(samePayload);
        assertThat(replayed.created()).isFalse();
        assertThat(replayed.order()).isSameAs(winner);

        when(orderRepository.findByIdempotencyKey("race-key-conflict"))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(new OrderRepositoryPort.StoredIdempotentOrder(winner, winnerHash)));
        when(orderRepository.saveNewIdempotent(any(Order.class), org.mockito.ArgumentMatchers.eq("race-key-conflict"), any(String.class)))
                .thenThrow(new DuplicateIdempotencyKeyException("race-key-conflict", new RuntimeException("23505")));

        PlaceOrderCommand differentPayload = new PlaceOrderCommand(
                "Mario",
                null,
                List.of(new PlaceOrderCommand.OrderItemCommand("Capricciosa", 1, null)),
                "race-key-conflict"
        );
        assertThatThrownBy(() -> service.placeOrder(differentPayload))
                .isInstanceOf(IdempotencyKeyConflictException.class);
    }

    @Test
    void placeOrder_withBlankOrOversizedIdempotencyKey_throwsInvalidOrderException() {
        List<PlaceOrderCommand.OrderItemCommand> items = List.of(
                new PlaceOrderCommand.OrderItemCommand("Margherita", 1, null)
        );
        assertThatThrownBy(() -> service.placeOrder(new PlaceOrderCommand("Mario", null, items, "   ")))
                .isInstanceOf(InvalidOrderException.class);
        assertThatThrownBy(() -> service.placeOrder(new PlaceOrderCommand("Mario", null, items, "k".repeat(129))))
                .isInstanceOf(InvalidOrderException.class);
    }

    @Test
    void placeOrder_withNullOrderItem_throwsInvalidOrderException() {
        PlaceOrderCommand command = new PlaceOrderCommand("Mario", null, Collections.singletonList(null));

        assertThatThrownBy(() -> service.placeOrder(command))
                .isInstanceOf(InvalidOrderException.class);
        verify(orderRepository, never()).save(any());
    }

    @Test
    void getOrderByCode_returnsOrderOrThrowsWhenMissing() {
        OrderCode code = OrderCode.of("AP-7K9M2P4X8Q3W");
        Order order = pendingOrder(code);
        when(orderRepository.findByOrderCode(code)).thenReturn(Optional.of(order));

        assertThat(service.getOrderByCode(code)).isSameAs(order);

        OrderCode missing = OrderCode.of("AP-MISSING12345");
        when(orderRepository.findByOrderCode(missing)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getOrderByCode(missing))
                .isInstanceOf(OrderNotFoundException.class);
    }

    @Test
    void getPendingQueueAndCurrentInProgressOrder_delegateToRepository() {
        Order pending = pendingOrder(OrderCode.of("AP-PENDING12345"));
        Order inProgress = inProgressOrder(OrderCode.of("AP-ACTIVE123456"));
        when(orderRepository.findPendingOrdersFifo()).thenReturn(List.of(pending));
        when(orderRepository.findInProgressOrder()).thenReturn(Optional.of(inProgress));

        assertThat(service.getPendingQueue()).containsExactly(pending);
        assertThat(service.getCurrentInProgressOrder()).contains(inProgress);
    }

    @Test
    void takeNextOrder_startsOldestPendingOrder() {
        Order next = pendingOrder(OrderCode.of("AP-NEXT12345678"));
        when(orderRepository.existsInProgressOrder()).thenReturn(false);
        when(orderRepository.findNextPendingOrderForUpdate()).thenReturn(Optional.of(next));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

        Order started = service.takeNextOrder();

        assertThat(started.getStatus()).isEqualTo(OrderStatus.IN_PROGRESS);
        assertThat(started.getStartedAt()).isEqualTo(FIXED_NOW);
        verify(orderRepository).save(next);
    }

    @Test
    void takeNextOrder_failsFastWhenAnOrderIsAlreadyInProgress() {
        when(orderRepository.existsInProgressOrder()).thenReturn(true);

        assertThatThrownBy(() -> service.takeNextOrder())
                .isInstanceOf(OrderAlreadyInProgressException.class);
        verify(orderRepository, never()).findNextPendingOrderForUpdate();
    }

    @Test
    void takeNextOrder_throwsNoPendingOrdersWhenQueueIsEmpty() {
        when(orderRepository.existsInProgressOrder()).thenReturn(false);
        when(orderRepository.findNextPendingOrderForUpdate()).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.takeNextOrder())
                .isInstanceOf(NoPendingOrdersException.class);
    }

    @Test
    void completeOrder_completesInProgressOrder() {
        OrderCode code = OrderCode.of("AP-ACTIVE123456");
        Order active = inProgressOrder(code);
        when(orderRepository.findByOrderCodeForUpdate(code)).thenReturn(Optional.of(active));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

        Order completed = service.completeOrder(code);

        assertThat(completed.getStatus()).isEqualTo(OrderStatus.COMPLETED);
        assertThat(completed.getCompletedAt()).isEqualTo(FIXED_NOW);
    }

    @Test
    void completeOrder_throwsWhenNotFoundOrInvalidState() {
        OrderCode missing = OrderCode.of("AP-MISSING12345");
        when(orderRepository.findByOrderCodeForUpdate(missing)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.completeOrder(missing))
                .isInstanceOf(OrderNotFoundException.class);

        OrderCode pendingCode = OrderCode.of("AP-PENDING12345");
        when(orderRepository.findByOrderCodeForUpdate(pendingCode)).thenReturn(Optional.of(pendingOrder(pendingCode)));
        assertThatThrownBy(() -> service.completeOrder(pendingCode))
                .isInstanceOf(InvalidOrderStateException.class);
    }

    private static Order pendingOrder(OrderCode code) {
        return Order.place(
                code,
                "Mario",
                null,
                List.of(new OrderItem("Margherita", 1, null)),
                FIXED_NOW.minusSeconds(120)
        );
    }

    private static Order inProgressOrder(OrderCode code) {
        Order order = pendingOrder(code);
        order.startPreparation(FIXED_NOW.minusSeconds(60));
        return order;
    }
}
