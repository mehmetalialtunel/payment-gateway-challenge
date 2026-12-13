package com.checkout.payment.gateway.model;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class PostPaymentRequestTest {

  private static final Validator VALIDATOR =
      Validation.buildDefaultValidatorFactory().getValidator();

  private static final YearMonth NEXT_MONTH = YearMonth.now(ZoneOffset.UTC).plusMonths(1);

  @Test
  void validRequestHasNoErrors() {
    assertThat(errorsFor(new RequestBuilder().build())).isEmpty();
  }

  @Test
  void cardNumberWithLettersIsRejected() {
    RequestBuilder builder = new RequestBuilder();
    builder.cardNumber = "22224053432488AB";

    assertThat(errorsFor(builder.build())).containsOnly("Card number must be 14-19 digits");
  }

  @Test
  void cardNumberWith13DigitsIsRejected() {
    RequestBuilder builder = new RequestBuilder();
    builder.cardNumber = "1234567891234";

    assertThat(errorsFor(builder.build())).containsOnly("Card number must be 14-19 digits");
  }

  @Test
  void cardNumberWith20DigitsIsRejected() {
    RequestBuilder builder = new RequestBuilder();
    builder.cardNumber = "12345678912345678912";

    assertThat(errorsFor(builder.build())).containsOnly("Card number must be 14-19 digits");
  }

  @Test
  void missingCardNumberIsRejected() {
    RequestBuilder builder = new RequestBuilder();
    builder.cardNumber = null;

    assertThat(errorsFor(builder.build())).containsOnly("Card number is required");
  }

  @Test
  void cardNumberWith14DigitsIsAccepted() {
    RequestBuilder builder = new RequestBuilder();
    builder.cardNumber = "12345678912345";

    assertThat(errorsFor(builder.build())).isEmpty();
  }

  @Test
  void cardNumberWith19DigitsIsAccepted() {
    RequestBuilder builder = new RequestBuilder();
    builder.cardNumber = "1234567891234567890";

    assertThat(errorsFor(builder.build())).isEmpty();
  }

  @Test
  void expiryMonthZeroIsRejected() {
    RequestBuilder builder = new RequestBuilder();
    builder.expiryMonth = 0;

    assertThat(errorsFor(builder.build())).containsOnly("Expiry month must be between 1 and 12");
  }

  @Test
  void expiryMonthThirteenIsRejected() {
    RequestBuilder builder = new RequestBuilder();
    builder.expiryMonth = 13;

    assertThat(errorsFor(builder.build())).containsOnly("Expiry month must be between 1 and 12");
  }

  @Test
  void missingExpiryMonthIsRejected() {
    RequestBuilder builder = new RequestBuilder();
    builder.expiryMonth = null;

    assertThat(errorsFor(builder.build())).containsOnly("Expiry month is required");
  }

  @Test
  void missingExpiryYearIsRejected() {
    RequestBuilder builder = new RequestBuilder();
    builder.expiryYear = null;

    assertThat(errorsFor(builder.build())).containsOnly("Expiry year is required");
  }

  @Test
  void cardExpiredLastMonthIsRejected() {
    YearMonth lastMonth = YearMonth.now(ZoneOffset.UTC).minusMonths(1);
    RequestBuilder builder = new RequestBuilder();
    builder.expiryMonth = lastMonth.getMonthValue();
    builder.expiryYear = lastMonth.getYear();

    assertThat(errorsFor(builder.build())).containsOnly("Card has expired");
  }

  @Test
  void cardExpiringThisMonthIsAccepted() {
    YearMonth thisMonth = YearMonth.now(ZoneOffset.UTC);
    RequestBuilder builder = new RequestBuilder();
    builder.expiryMonth = thisMonth.getMonthValue();
    builder.expiryYear = thisMonth.getYear();

    assertThat(errorsFor(builder.build())).isEmpty();
  }

  @Test
  void unsupportedCurrencyIsRejected() {
    RequestBuilder builder = new RequestBuilder();
    builder.currency = "JPY";

    assertThat(errorsFor(builder.build())).containsOnly("Currency must be one of GBP, USD and EUR");
  }

  @Test
  void missingCurrencyIsRejected() {
    RequestBuilder builder = new RequestBuilder();
    builder.currency = null;

    assertThat(errorsFor(builder.build())).containsOnly("Currency is required");
  }

  @Test
  void lowercaseCurrencyIsAcceptedAndUppercased() {
    RequestBuilder builder = new RequestBuilder();
    builder.currency = "gbp";

    PostPaymentRequest request = builder.build();

    assertThat(errorsFor(request)).isEmpty();
    assertThat(request.currency()).isEqualTo("GBP");
  }

  @Test
  void zeroAmountIsRejected() {
    RequestBuilder builder = new RequestBuilder();
    builder.amount = 0L;

    assertThat(errorsFor(builder.build())).containsOnly("Amount must be greater than zero");
  }

  @Test
  void negativeAmountIsRejected() {
    RequestBuilder builder = new RequestBuilder();
    builder.amount = -100L;

    assertThat(errorsFor(builder.build())).containsOnly("Amount must be greater than zero");
  }

  @Test
  void missingAmountIsRejected() {
    RequestBuilder builder = new RequestBuilder();
    builder.amount = null;

    assertThat(errorsFor(builder.build())).containsOnly("Amount is required");
  }

  @Test
  void cvvWithTwoDigitsIsRejected() {
    RequestBuilder builder = new RequestBuilder();
    builder.cvv = "12";

    assertThat(errorsFor(builder.build())).containsOnly("CVV must be 3 or 4 digits");
  }

  @Test
  void cvvWithFiveDigitsIsRejected() {
    RequestBuilder builder = new RequestBuilder();
    builder.cvv = "12345";

    assertThat(errorsFor(builder.build())).containsOnly("CVV must be 3 or 4 digits");
  }

  @Test
  void cvvWithLettersIsRejected() {
    RequestBuilder builder = new RequestBuilder();
    builder.cvv = "125A";

    assertThat(errorsFor(builder.build())).containsOnly("CVV must be 3 or 4 digits");
  }

  @Test
  void cvvWithLeadingZeroIsAccepted() {
    RequestBuilder builder = new RequestBuilder();
    builder.cvv = "097";

    assertThat(errorsFor(builder.build())).isEmpty();
  }

  @Test
  void cvvWithFourDigitsIsAccepted() {
    RequestBuilder builder = new RequestBuilder();
    builder.cvv = "1234";

    assertThat(errorsFor(builder.build())).isEmpty();
  }

  private static class RequestBuilder {
    String cardNumber = "2222405343248877";
    Integer expiryMonth = NEXT_MONTH.getMonthValue();
    Integer expiryYear = NEXT_MONTH.getYear();
    String currency = "GBP";
    Long amount = 100L;
    String cvv = "123";

    PostPaymentRequest build() {
      return new PostPaymentRequest(cardNumber, expiryMonth, expiryYear, currency, amount, cvv);
    }
  }

  private static Set<String> errorsFor(PostPaymentRequest request) {
    return VALIDATOR.validate(request).stream()
        .map(ConstraintViolation::getMessage)
        .collect(Collectors.toSet());
  }
}