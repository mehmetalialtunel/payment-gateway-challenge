package com.checkout.payment.gateway.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.Locale;

public record PostPaymentRequest(

    @JsonProperty("card_number")
    @NotBlank(message = "Card number is required")
    @Pattern(regexp = "\\d{14,19}", message = "Card number must be 14-19 digits")
    String cardNumber,

    @JsonProperty("expiry_month")
    @NotNull(message = "Expiry month is required")
    @Min(value = 1, message = "Expiry month must be between 1 and 12")
    @Max(value = 12, message = "Expiry month must be between 1 and 12")
    Integer expiryMonth,

    @JsonProperty("expiry_year")
    @NotNull(message = "Expiry year is required")
    Integer expiryYear,

    @NotBlank(message = "Currency is required")
    @Pattern(regexp = "GBP|USD|EUR", message = "Currency must be one of GBP, USD and EUR")
    String currency,

    @NotNull(message = "Amount is required")
    @Positive(message = "Amount must be greater than zero")
    Long amount,

    @NotBlank(message = "CVV is required")
    @Pattern(regexp = "\\d{3,4}", message = "CVV must be 3 or 4 digits")
    String cvv
) {

  public PostPaymentRequest {
    if (currency != null) {
      currency = currency.toUpperCase(Locale.ROOT);
    }
  }

  @JsonIgnore
  @AssertTrue(message = "Card has expired")
  public boolean isNotExpired() {
    if (expiryMonth == null || expiryYear == null || expiryMonth < 1 || expiryMonth > 12) {
      return true;
    }
    YearMonth now = YearMonth.now(ZoneOffset.UTC);
    return expiryYear > now.getYear()
        || (expiryYear == now.getYear() && expiryMonth >= now.getMonthValue());
  }

  @Override
  public String toString() {
    return "PostPaymentRequest[currency=" + currency + ", amount=" + amount + "]";
  }
}