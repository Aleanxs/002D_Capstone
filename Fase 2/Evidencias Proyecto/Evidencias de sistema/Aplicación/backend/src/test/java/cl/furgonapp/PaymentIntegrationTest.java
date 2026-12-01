package cl.furgonapp;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import cl.furgonapp.payments.*;
import cl.furgonapp.shared.Repositories;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.*;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Flujo de pago con un Webpay falso: no se conecta a Transbank. */
@SpringBootTest(
  properties = "spring.datasource.url=jdbc:h2:mem:payment-tests;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=0;LOCK_TIMEOUT=10000"
)
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DirtiesContext
@Transactional
class PaymentIntegrationTest {

  static class FakeWebpay implements WebpayClient {

    final Map<String, BigDecimal> amounts = new HashMap<>();
    final Map<String, String> orders = new HashMap<>();
    String lastReturnUrl;
    boolean approve = true;

    @Override
    public Created create(String buyOrder, String sessionId, BigDecimal amount, String returnUrl) {
      assertThat(buyOrder).hasSizeLessThanOrEqualTo(26);
      assertThat(sessionId).hasSizeLessThanOrEqualTo(61);
      var token = UUID.randomUUID().toString().replace("-", "") + "00000000000000000000000000000000";
      amounts.put(token, amount);
      orders.put(token, buyOrder);
      lastReturnUrl = returnUrl;
      return new Created(token, "https://webpay3gint.transbank.cl/webpayserver/initTransaction");
    }

    @Override
    public Result commit(String token) {
      return new Result(
        approve ? "AUTHORIZED" : "FAILED",
        approve ? 0 : -1,
        amounts.get(token),
        orders.get(token),
        "1213",
        "XXXXXXXXXXXX6623",
        "VN",
        0,
        "2026-11-05T16:41:21.063Z"
      );
    }

    @Override
    public Result status(String token) {
      return commit(token);
    }
  }

  @TestConfiguration
  static class Config {

    @Bean
    @Primary
    FakeWebpay fakeWebpay() {
      return new FakeWebpay();
    }
  }

  @Autowired
  MockMvc mvc;

  @Autowired
  ObjectMapper json;

  @Autowired
  Repositories r;

  @Autowired
  PaymentRepository payments;

  @Autowired
  FakeWebpay webpay;

  String login(String email) throws Exception {
    var body = mvc
      .perform(
        post("/api/auth/login")
          .contentType("application/json")
          .content(json.writeValueAsString(Map.of("email", email, "password", "FurgonDemo2026!")))
      )
      .andExpect(status().isOk())
      .andReturn()
      .getResponse()
      .getContentAsString();
    return json.readTree(body).get("token").asText();
  }

  UUID contractId() {
    var guardian = r.users().findByEmailIgnoreCase("familia@furgonapp.demo").orElseThrow();
    return r.contracts().findByGuardianId(guardian.id).get(0).id;
  }

  JsonNode start(String token, UUID contract, int expected) throws Exception {
    var body = mvc
      .perform(
        post("/api/payments/webpay")
          .header("Authorization", "Bearer " + token)
          .contentType("application/json")
          .content(
            json.writeValueAsString(
              Map.of("contractId", contract, "origin", "http://127.0.0.1:3000")
            )
          )
      )
      .andExpect(status().is(expected))
      .andReturn()
      .getResponse()
      .getContentAsString();
    return body.isEmpty() ? null : json.readTree(body);
  }

  String returnFromWebpay(String param, String value) throws Exception {
    return mvc
      .perform(post("/api/payments/webpay/return").param(param, value))
      .andExpect(status().isSeeOther())
      .andReturn()
      .getResponse()
      .getHeader("Location");
  }

  @Test
  void approvedPaymentSplitsCommissionAndLeavesDriverPayoutPending() throws Exception {
    var guardian = login("familia@furgonapp.demo");
    var contract = r.contracts().findById(contractId()).orElseThrow();
    var started = start(guardian, contract.id, 200);
    assertThat(webpay.lastReturnUrl).isEqualTo(
      "http://127.0.0.1:3000/api/payments/webpay/return"
    );
    var token = started.get("token").asText();

    var location = returnFromWebpay("token_ws", token);
    assertThat(location).startsWith("/apoderado/pagos?resultado=aprobado");

    var p = payments.lockByToken(token).orElseThrow();
    assertThat(p.status).isEqualTo(PaymentStatus.PAGADO);
    assertThat(p.amount).isEqualByComparingTo(contract.monthlyPrice);
    // 10 % de 75.000 = 7.500 para la plataforma; 67.500 para el furgonista.
    assertThat(p.commissionAmount).isEqualByComparingTo("7500");
    assertThat(p.driverAmount).isEqualByComparingTo("67500");
    assertThat(p.payoutStatus).isEqualTo(PayoutStatus.POR_PAGAR);
    assertThat(p.cardLastDigits).isEqualTo("6623");
    assertThat(p.period).isEqualTo(
      YearMonth.from(contract.createdAt.atZone(PaymentService.ZONE)).toString()
    );

    // Recargar la página de retorno no vuelve a cobrar ni cambia el pago.
    assertThat(returnFromWebpay("token_ws", token)).contains("resultado=aprobado");

    // Un segundo pago corresponde al mes siguiente.
    var second = start(guardian, contract.id, 200).get("token").asText();
    returnFromWebpay("token_ws", second);
    assertThat(payments.lockByToken(second).orElseThrow().period).isEqualTo(
      YearMonth.parse(p.period).plusMonths(1).toString()
    );

    // El administrador registra la transferencia al furgonista.
    var admin = login("admin@furgonapp.demo");
    mvc
      .perform(
        post("/api/admin/payouts/" + p.driverId)
          .header("Authorization", "Bearer " + admin)
          .contentType("application/json")
          .content("{\"reference\":\"Transferencia 123\"}")
      )
      .andExpect(status().isOk())
      .andExpect(jsonPath("$.payments").value(2))
      .andExpect(jsonPath("$.total").value(135000));
    assertThat(payments.lockByToken(token).orElseThrow().payoutStatus).isEqualTo(
      PayoutStatus.PAGADO
    );
    mvc
      .perform(
        post("/api/admin/payouts/" + p.driverId)
          .header("Authorization", "Bearer " + admin)
          .contentType("application/json")
          .content("{\"reference\":\"Otra\"}")
      )
      .andExpect(status().isConflict());
  }

  @Test
  void rejectedAndAbortedPaymentsDoNotCountAsPaid() throws Exception {
    var guardian = login("familia@furgonapp.demo");
    var contract = contractId();
    webpay.approve = false;
    try {
      var rejected = start(guardian, contract, 200).get("token").asText();
      assertThat(returnFromWebpay("token_ws", rejected)).contains("resultado=rechazado");
      var p = payments.lockByToken(rejected).orElseThrow();
      assertThat(p.status).isEqualTo(PaymentStatus.RECHAZADO);
      assertThat(p.period).isNull();
      assertThat(p.payoutStatus).isEqualTo(PayoutStatus.NO_APLICA);
    } finally {
      webpay.approve = true;
    }
    var aborted = start(guardian, contract, 200).get("token").asText();
    assertThat(returnFromWebpay("TBK_TOKEN", aborted)).contains("resultado=anulado");
    assertThat(payments.lockByToken(aborted).orElseThrow().status).isEqualTo(
      PaymentStatus.ANULADO
    );
    assertThat(returnFromWebpay("token_ws", "desconocido")).contains("resultado=error");
  }

  @Test
  void onlyTheContractGuardianCanPay() throws Exception {
    start(login("maria@furgonapp.demo"), contractId(), 403);
    start(login("carlos@furgonapp.demo"), contractId(), 403);
  }

  @Test
  void driverSavesPayoutAccountAndSeesItInWorkspace() throws Exception {
    var driver = login("carlos@furgonapp.demo");
    mvc
      .perform(
        put("/api/payments/payout-account")
          .header("Authorization", "Bearer " + driver)
          .contentType("application/json")
          .content(
            json.writeValueAsString(
              Map.of(
                "bank", "BancoEstado",
                "accountType", "Cuenta RUT",
                "accountNumber", "12345678",
                "holderName", "Carlos González",
                "holderRut", "12.345.678-5",
                "email", "carlos@furgonapp.demo"
              )
            )
          )
      )
      .andExpect(status().isOk());
    mvc
      .perform(get("/api/workspace").header("Authorization", "Bearer " + driver))
      .andExpect(status().isOk())
      .andExpect(jsonPath("$.payoutAccount.bank").value("BancoEstado"))
      .andExpect(jsonPath("$.commissionPercentage").value(10));
    // Los datos bancarios no aparecen en la vista pública del furgonista.
    var guardian = login("maria@furgonapp.demo");
    var publicView = mvc
      .perform(
        get("/api/drivers/" + r.drivers().findAll().stream()
          .filter(d -> r.users().findById(d.userId).orElseThrow().email.equals("carlos@furgonapp.demo"))
          .findFirst().orElseThrow().id)
          .header("Authorization", "Bearer " + guardian)
      )
      .andReturn()
      .getResponse()
      .getContentAsString();
    assertThat(publicView).doesNotContain("12345678");
  }
}
