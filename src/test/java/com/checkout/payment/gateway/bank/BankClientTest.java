package com.checkout.payment.gateway.bank;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.checkout.payment.gateway.exception.BankUnavailableException;
import com.checkout.payment.gateway.model.PostPaymentRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

class BankClientTest {

  private static final String BANK_URL = "http://bank.test";

  private MockRestServiceServer bank;
  private BankClient bankClient;

  @BeforeEach
  void setUp() {
    RestTemplate restTemplate = new RestTemplate();
    bank = MockRestServiceServer.createServer(restTemplate);
    bankClient = new BankClient(restTemplate, BANK_URL);
  }

  @Test
  void returnsTrueWhenBankAuthorizesThePayment() {
    bank.expect(requestTo(BANK_URL + "/payments"))
        .andExpect(method(HttpMethod.POST))
        .andExpect(content().json("""
            {
              "card_number": "2222405343248877",
              "expiry_date": "04/2030",
              "currency": "GBP",
              "amount": 100,
              "cvv": "123"
            }
            """))
        .andRespond(withSuccess("""
            {"authorized": true, "authorization_code": "abc-123"}
            """, MediaType.APPLICATION_JSON));

    boolean authorized = bankClient.authorize(request());

    assertThat(authorized).isTrue();
    bank.verify();
  }

  @Test
  void throwsWhenBankIsUnavailable() {
    bank.expect(requestTo(BANK_URL + "/payments"))
        .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

    assertThatThrownBy(() -> bankClient.authorize(request()))
        .isInstanceOf(BankUnavailableException.class);
  }

  @Test
  void returnsFalseWhenBankDeclinesThePayment() {
    bank.expect(requestTo(BANK_URL + "/payments"))
        .andRespond(withSuccess("""
            {"authorized": false, "authorization_code": ""}
            """, MediaType.APPLICATION_JSON));

    boolean authorized = bankClient.authorize(request());

    assertThat(authorized).isFalse();
  }

  private static PostPaymentRequest request() {
    return new PostPaymentRequest("2222405343248877", 4, 2030, "GBP", 100L, "123");
  }
}