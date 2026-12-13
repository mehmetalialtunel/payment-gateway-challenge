package com.checkout.payment.gateway.bank;

import com.checkout.payment.gateway.model.PostPaymentRequest;

public interface AcquiringBank {

  /**
   * Asks the acquiring bank to authorize a payment.
   *
   * @return true if the bank authorized the payment, false if it declined it
   * @throws com.checkout.payment.gateway.exception.BankUnavailableException
   *     if the bank could not be reached or returned an error
   */
  boolean authorize(PostPaymentRequest request);
}