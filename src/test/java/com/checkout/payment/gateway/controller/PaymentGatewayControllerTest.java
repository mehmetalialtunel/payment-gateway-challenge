package com.checkout.payment.gateway.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.checkout.payment.gateway.bank.AcquiringBank;
import com.checkout.payment.gateway.enums.PaymentStatus;
import com.checkout.payment.gateway.exception.BankUnavailableException;
import com.checkout.payment.gateway.model.PaymentResponse;
import com.checkout.payment.gateway.repository.PaymentsRepository;
import com.jayway.jsonpath.JsonPath;
import java.time.Year;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

@SpringBootTest
@AutoConfigureMockMvc
class PaymentGatewayControllerTest {

  @Autowired
  private MockMvc mvc;

  @Autowired
  private PaymentsRepository paymentsRepository;

  @MockBean
  private AcquiringBank acquiringBank;

  @Test
  void whenPaymentWithIdExistThenCorrectPaymentIsReturned() throws Exception {
    PaymentResponse payment = new PaymentResponse(UUID.randomUUID(), PaymentStatus.AUTHORIZED,
        "4321", 12, 2030, "USD", 10L);
    paymentsRepository.add(payment);

    mvc.perform(MockMvcRequestBuilders.get("/v1/payments/" + payment.id()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(payment.id().toString()))
        .andExpect(jsonPath("$.status").value("Authorized"))
        .andExpect(jsonPath("$.card_number_last_four").value("4321"))
        .andExpect(jsonPath("$.expiry_month").value(12))
        .andExpect(jsonPath("$.expiry_year").value(2030))
        .andExpect(jsonPath("$.currency").value("USD"))
        .andExpect(jsonPath("$.amount").value(10));
  }

  @Test
  void whenPaymentWithIdDoesNotExistThen404IsReturned() throws Exception {
    mvc.perform(MockMvcRequestBuilders.get("/v1/payments/" + UUID.randomUUID()))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.detail").value("Payment not found"));
  }

  @Test
  void whenCardNumberIsInvalidThenPaymentIsRejected() throws Exception {
    mvc.perform(MockMvcRequestBuilders.post("/v1/payments")
            .contentType(MediaType.APPLICATION_JSON)
            .content(paymentRequest("1234", "GBP", "100", "123")))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value("Rejected"))
        .andExpect(jsonPath("$.errors.length()").value(1))
        .andExpect(jsonPath("$.errors[0]").value("Card number must be 14-19 digits"));
  }

  @Test
  void whenBodyIsMalformedThenPaymentIsRejected() throws Exception {
    mvc.perform(MockMvcRequestBuilders.post("/v1/payments")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{ this is not json"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value("Rejected"))
        .andExpect(jsonPath("$.errors[0]").value("Request body is missing or malformed"));
  }

  @Test
  void whenCurrencyAndCvvAreInvalidThenBothErrorsAreReturned() throws Exception {
    mvc.perform(MockMvcRequestBuilders.post("/v1/payments")
            .contentType(MediaType.APPLICATION_JSON)
            .content(paymentRequest("12345678912345", "JPY", "100", "12")))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value("Rejected"))
        .andExpect(jsonPath("$.errors.length()").value(2))
        .andExpect(jsonPath("$.errors[0]").value("CVV must be 3 or 4 digits"))
        .andExpect(jsonPath("$.errors[1]").value("Currency must be one of GBP, USD and EUR"));
  }

  @Test
  void whenCvvIsMissingThenPaymentIsRejected() throws Exception {
    String body = """
        {
          "card_number": "12345678912345",
          "expiry_month": 12,
          "expiry_year": %d,
          "currency": "GBP",
          "amount": 100
        }
        """.formatted(Year.now().getValue() + 1);

    mvc.perform(MockMvcRequestBuilders.post("/v1/payments")
            .contentType(MediaType.APPLICATION_JSON)
            .content(body))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value("Rejected"))
        .andExpect(jsonPath("$.errors.length()").value(1))
        .andExpect(jsonPath("$.errors[0]").value("CVV is required"));
  }

  @Test
  void whenAmountHasDecimalPointsThenPaymentIsRejected() throws Exception {
    mvc.perform(MockMvcRequestBuilders.post("/v1/payments")
            .contentType(MediaType.APPLICATION_JSON)
            .content(paymentRequest("12345678912345", "GBP", "100.5", "1234")))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value("Rejected"))
        .andExpect(jsonPath("$.errors.length()").value(1))
        .andExpect(jsonPath("$.errors[0]").value("Request body is missing or malformed"));
  }

  @Test
  void whenBankAuthorizesThenPaymentIsAuthorized() throws Exception {
    when(acquiringBank.authorize(any())).thenReturn(true);

    mvc.perform(MockMvcRequestBuilders.post("/v1/payments")
            .contentType(MediaType.APPLICATION_JSON)
            .content(paymentRequest("2222405343248877", "GBP", "100", "123")))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.id").isNotEmpty())
        .andExpect(jsonPath("$.status").value("Authorized"))
        .andExpect(jsonPath("$.card_number_last_four").value("8877"))
        .andExpect(jsonPath("$.expiry_month").value(12))
        .andExpect(jsonPath("$.currency").value("GBP"))
        .andExpect(jsonPath("$.amount").value(100))
        .andExpect(jsonPath("$.card_number").doesNotExist())
        .andExpect(jsonPath("$.cvv").doesNotExist())
        .andExpect(header().exists("Location"));
  }

  @Test
  void whenRequestIsRejectedThenBankIsNotCalled() throws Exception {
    mvc.perform(MockMvcRequestBuilders.post("/v1/payments")
            .contentType(MediaType.APPLICATION_JSON)
            .content(paymentRequest("1234", "GBP", "100", "123")))
        .andExpect(status().isBadRequest());

    verifyNoInteractions(acquiringBank);
  }

  @Test
  void whenBankDeclinesThenPaymentIsDeclined() throws Exception {
    when(acquiringBank.authorize(any())).thenReturn(false);

    mvc.perform(MockMvcRequestBuilders.post("/v1/payments")
            .contentType(MediaType.APPLICATION_JSON)
            .content(paymentRequest("12345678912346", "GBP", "100", "1234")))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.status").value("Declined"));
  }

  @Test
  void whenBankIsUnavailableThen502IsReturned() throws Exception {
    when(acquiringBank.authorize(any()))
        .thenThrow(new BankUnavailableException("Bank call failed", null));

    mvc.perform(MockMvcRequestBuilders.post("/v1/payments")
            .contentType(MediaType.APPLICATION_JSON)
            .content(paymentRequest("12345678912346", "GBP", "100", "1234")))
        .andExpect(status().isBadGateway())
        .andExpect(jsonPath("$.detail")
            .value("Acquiring bank is unavailable, please try again later"));
  }

  @Test
  void whenUnexpectedErrorHappensThen500IsReturned() throws Exception {
    when(acquiringBank.authorize(any())).thenThrow(new IllegalStateException("Something broke"));

    mvc.perform(MockMvcRequestBuilders.post("/v1/payments")
            .contentType(MediaType.APPLICATION_JSON)
            .content(paymentRequest("2222405343248877", "GBP", "100", "123")))
        .andExpect(status().isInternalServerError())
        .andExpect(jsonPath("$.detail").value("Unexpected error, please try again later"));
  }

  @Test
  void whenPaymentIdIsNotAUuidThen400IsReturned() throws Exception {
    mvc.perform(MockMvcRequestBuilders.get("/v1/payments/1234A"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.detail").value("Payment ID is not valid"));
  }

  @Test
  void everyResponseHasARequestId() throws Exception {
    mvc.perform(MockMvcRequestBuilders.get("/v1/payments/" + UUID.randomUUID()))
        .andExpect(header().exists("X-Request-Id"));
  }

  @Test
  void whenHttpMethodIsNotSupportedThen405ProblemIsReturned() throws Exception {
    mvc.perform(MockMvcRequestBuilders.put("/v1/payments")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{}"))
        .andExpect(status().isMethodNotAllowed())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.status").value(405));
  }

  @Test
  void whenContentTypeIsNotJsonThen415ProblemIsReturned() throws Exception {
    mvc.perform(MockMvcRequestBuilders.post("/v1/payments")
            .contentType(MediaType.TEXT_PLAIN)
            .content("hello"))
        .andExpect(status().isUnsupportedMediaType())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.status").value(415));
  }

  @Test
  void whenUrlIsUnknownThen404ProblemIsReturned() throws Exception {
    mvc.perform(MockMvcRequestBuilders.get("/v1/unknown"))
        .andExpect(status().isNotFound())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.status").value(404));
  }

  @Test
  void whenPaymentIsCreatedThenItCanBeRetrievedById() throws Exception {
    when(acquiringBank.authorize(any())).thenReturn(true);

    MockHttpServletResponse created = mvc.perform(MockMvcRequestBuilders.post("/v1/payments")
            .contentType(MediaType.APPLICATION_JSON)
            .content(paymentRequest("12345678912347", "GBP", "100", "1234")))
        .andExpect(status().isCreated())
        .andReturn().getResponse();

    String location = created.getHeader("Location");
    String id = JsonPath.read(created.getContentAsString(), "$.id");

    mvc.perform(MockMvcRequestBuilders.get(location))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(id))
        .andExpect(jsonPath("$.status").value("Authorized"))
        .andExpect(jsonPath("$.card_number_last_four").value("2347"))
        .andExpect(jsonPath("$.expiry_month").value(12))
        .andExpect(jsonPath("$.expiry_year").value(Year.now().getValue() + 1))
        .andExpect(jsonPath("$.currency").value("GBP"))
        .andExpect(jsonPath("$.amount").value(100));
  }

  private static String paymentRequest(String cardNumber, String currency, String amount,
      String cvv) {
    return """
        {
          "card_number": "%s",
          "expiry_month": 12,
          "expiry_year": %d,
          "currency": "%s",
          "amount": %s,
          "cvv": "%s"
        }
        """.formatted(cardNumber, Year.now().getValue() + 1, currency, amount, cvv);
  }
}
