package com.awesomepizza.shared.web;

import com.awesomepizza.order.domain.exception.IdempotencyKeyConflictException;
import com.awesomepizza.order.domain.exception.InvalidOrderException;
import com.awesomepizza.order.domain.exception.InvalidOrderStateException;
import com.awesomepizza.order.domain.exception.NoPendingOrdersException;
import com.awesomepizza.order.domain.exception.OrderAlreadyInProgressException;
import com.awesomepizza.order.domain.exception.OrderNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.net.URI;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(OrderNotFoundException.class)
    public ProblemDetail handleOrderNotFound(OrderNotFoundException ex) {
        ProblemDetail problem = createProblem(HttpStatus.NOT_FOUND, "order-not-found", "Order not found", ex.getMessage());
        problem.setProperty("orderCode", ex.getOrderCode().value());
        return problem;
    }

    @ExceptionHandler(NoPendingOrdersException.class)
    public ProblemDetail handleNoPendingOrders(NoPendingOrdersException ex) {
        return createProblem(HttpStatus.NOT_FOUND, "no-pending-orders", "No pending orders", ex.getMessage());
    }

    @ExceptionHandler(OrderAlreadyInProgressException.class)
    public ProblemDetail handleOrderAlreadyInProgress(OrderAlreadyInProgressException ex) {
        return createProblem(HttpStatus.CONFLICT, "order-already-in-progress", "Order already in progress", ex.getMessage());
    }

    @ExceptionHandler(IdempotencyKeyConflictException.class)
    public ProblemDetail handleIdempotencyKeyConflict(IdempotencyKeyConflictException ex) {
        ProblemDetail problem = createProblem(
                HttpStatus.CONFLICT,
                "idempotency-key-conflict",
                "Idempotency key conflict",
                ex.getMessage()
        );
        problem.setProperty("idempotencyKey", ex.getIdempotencyKey());
        return problem;
    }

    @ExceptionHandler(InvalidOrderStateException.class)
    public ProblemDetail handleInvalidOrderState(InvalidOrderStateException ex) {
        ProblemDetail problem = createProblem(HttpStatus.CONFLICT, "invalid-order-state", "Invalid order state transition", ex.getMessage());
        problem.setProperty("orderCode", ex.getOrderCode().value());
        problem.setProperty("currentStatus", ex.getCurrentStatus().name());
        problem.setProperty("targetStatus", ex.getTargetStatus().name());
        return problem;
    }

    @ExceptionHandler(InvalidOrderException.class)
    public ProblemDetail handleInvalidOrder(InvalidOrderException ex) {
        return createProblem(HttpStatus.BAD_REQUEST, "invalid-order", "Invalid order request", ex.getMessage());
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request
    ) {
        ProblemDetail problem = createProblem(
                HttpStatus.BAD_REQUEST,
                "validation-error",
                "Validation failed",
                "One or more request fields failed validation"
        );
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            fieldErrors.putIfAbsent(error.getField(), error.getDefaultMessage());
        }
        problem.setProperty("fieldErrors", fieldErrors);
        return createResponseEntity(problem, headers, HttpStatus.BAD_REQUEST, request);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request
    ) {
        ProblemDetail problem = createProblem(
                HttpStatus.BAD_REQUEST,
                "malformed-request",
                "Malformed JSON request",
                "Request body is missing or malformed"
        );
        return createResponseEntity(problem, headers, HttpStatus.BAD_REQUEST, request);
    }

    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    public ProblemDetail handleOptimisticLockingFailure(ObjectOptimisticLockingFailureException ex) {
        return createProblem(
                HttpStatus.CONFLICT,
                "concurrent-modification",
                "Concurrent order update",
                "The order was modified concurrently by another request; please retry"
        );
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpectedException(Exception ex) {
        log.error("Unhandled exception while processing request", ex);
        return createProblem(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "internal-error",
                "Internal server error",
                "An unexpected error occurred"
        );
    }

    private ProblemDetail createProblem(HttpStatus status, String typeSlug, String title, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(URI.create("urn:awesome-pizza:error:" + typeSlug));
        problem.setTitle(title);
        problem.setProperty("timestamp", Instant.now());
        return problem;
    }
}
