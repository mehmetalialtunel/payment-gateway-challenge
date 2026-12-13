package com.checkout.payment.gateway.bank;

import com.checkout.payment.gateway.exception.BankUnavailableException;
import com.checkout.payment.gateway.model.PostPaymentRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;

@Component
public class BankClient implements AcquiringBank {

  private static final Logger LOG = LoggerFactory.getLogger(BankClient.class);

  private final RestTemplate restTemplate;
  private final String paymentsUrl;

  public BankClient(RestTemplate restTemplate, @Value("${bank.base-url}") String baseUrl) {
    this.restTemplate = restTemplate;
    this.paymentsUrl = baseUrl + "/payments";
  }

  @Override
  public boolean authorize(PostPaymentRequest request) {
    try {
      BankPaymentResponse response = restTemplate.postForObject(
          paymentsUrl, BankPaymentRequest.from(request), BankPaymentResponse.class);
      if (response == null) {
        LOG.warn("Bank call failed: empty response");
        throw new BankUnavailableException("Bank returned an empty response", null);
      }
      return response.authorized();
    } catch (RestClientResponseException ex) {
      LOG.warn("Bank call failed: bank returned status {}", ex.getStatusCode().value());
      throw new BankUnavailableException("Bank call failed", ex);
    } catch (RestClientException ex) {
      LOG.warn("Bank call failed: {}", ex.getMessage());
      throw new BankUnavailableException("Bank call failed", ex);
    }
  }
}