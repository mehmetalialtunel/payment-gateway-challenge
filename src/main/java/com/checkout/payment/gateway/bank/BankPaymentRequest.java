package com.checkout.payment.gateway.bank;

import com.checkout.payment.gateway.model.PostPaymentRequest;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.Locale;

public record BankPaymentRequest(
    @JsonProperty("card_number") String cardNumber,
    @JsonProperty("expiry_date") String expiryDate,
    String currency,
    Long amount,
    String cvv
) {

  public static BankPaymentRequest from(PostPaymentRequest request) {
    String expiryDate = String.format(Locale.ROOT, "%02d/%d",
        request.expiryMonth(), request.expiryYear());
    return new BankPaymentRequest(request.cardNumber(), expiryDate, request.currency(),
        request.amount(), request.cvv());
  }

  @Override
  public String toString() {
    return "BankPaymentRequest[currency=" + currency + ", amount=" + amount + "]";
  }
}
