package com.checkout.payment.gateway.exception;

import com.checkout.payment.gateway.model.RejectedPaymentResponse;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.ObjectError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@ControllerAdvice
public class CommonExceptionHandler extends ResponseEntityExceptionHandler {

  private static final Logger LOG = LoggerFactory.getLogger(CommonExceptionHandler.class);

  @Override
  protected ResponseEntity<Object> handleMethodArgumentNotValid(
      MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status,
      WebRequest request) {
    List<String> errors = ex.getBindingResult().getAllErrors().stream()
        .map(ObjectError::getDefaultMessage)
        .sorted()
        .toList();
    LOG.info("Payment request rejected: {}", errors);
    return ResponseEntity.badRequest().body(RejectedPaymentResponse.of(errors));
  }

  @Override
  protected ResponseEntity<Object> handleHttpMessageNotReadable(
      HttpMessageNotReadableException ex, HttpHeaders headers, HttpStatusCode status,
      WebRequest request) {
    LOG.info("Payment request rejected: body missing or malformed");
    return ResponseEntity.badRequest()
        .body(RejectedPaymentResponse.of(List.of("Request body is missing or malformed")));
  }

  @Override
  protected ResponseEntity<Object> handleTypeMismatch(TypeMismatchException ex,
      HttpHeaders headers, HttpStatusCode status, WebRequest request) {
    LOG.info("Request rejected: payment ID is not a valid UUID");
    return problem(HttpStatus.BAD_REQUEST, "Payment ID is not valid");
  }

  @ExceptionHandler(PaymentNotFoundException.class)
  public ResponseEntity<Object> handlePaymentNotFound(PaymentNotFoundException ex) {
    LOG.info("{}", ex.getMessage());
    return problem(HttpStatus.NOT_FOUND, "Payment not found");
  }

  @ExceptionHandler(BankUnavailableException.class)
  public ResponseEntity<Object> handleBankUnavailable(BankUnavailableException ex) {
    return problem(HttpStatus.BAD_GATEWAY,
        "Acquiring bank is unavailable, please try again later");
  }

  @ExceptionHandler(RuntimeException.class)
  public ResponseEntity<Object> handleUnexpected(RuntimeException ex) {
    LOG.error("Unexpected error while handling request", ex);
    return problem(HttpStatus.INTERNAL_SERVER_ERROR,
        "Unexpected error, please try again later");
  }

  private static ResponseEntity<Object> problem(HttpStatus status, String detail) {
    return ResponseEntity.status(status).body(ProblemDetail.forStatusAndDetail(status, detail));
  }
}