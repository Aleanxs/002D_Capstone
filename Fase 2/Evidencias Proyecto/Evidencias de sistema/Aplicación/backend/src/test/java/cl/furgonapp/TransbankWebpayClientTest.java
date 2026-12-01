package cl.furgonapp;

import static org.assertj.core.api.Assertions.*;

import cl.furgonapp.payments.TransbankWebpayClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.jupiter.api.*;

/** Comprueba rutas, cabeceras y lectura de respuestas con un servidor local que imita a Transbank. */
class TransbankWebpayClientTest {

  HttpServer server;
  final List<String> calls = new ArrayList<>();
  final List<String> bodies = new ArrayList<>();

  @BeforeEach
  void start() throws Exception {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/", ex -> {
      calls.add(
        ex.getRequestMethod() + " " + ex.getRequestURI().getPath() + " " +
        ex.getRequestHeaders().getFirst("Tbk-Api-Key-Id")
      );
      bodies.add(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
      var response = ex.getRequestMethod().equals("POST")
        ? "{\"token\":\"tok123\",\"url\":\"https://webpay3gint.transbank.cl/webpayserver/initTransaction\"}"
        : "{\"vci\":\"TSY\",\"amount\":75000,\"status\":\"AUTHORIZED\",\"buy_order\":\"FA1\",\"session_id\":\"s\"," +
          "\"card_detail\":{\"card_number\":\"6623\"},\"accounting_date\":\"1105\"," +
          "\"transaction_date\":\"2026-11-05T16:41:21.063Z\",\"authorization_code\":\"1213\"," +
          "\"payment_type_code\":\"VN\",\"response_code\":0,\"installments_number\":0}";
      var bytes = response.getBytes(StandardCharsets.UTF_8);
      ex.getResponseHeaders().add("Content-Type", "application/json");
      ex.sendResponseHeaders(200, bytes.length);
      ex.getResponseBody().write(bytes);
      ex.close();
    });
    server.start();
  }

  @AfterEach
  void stop() {
    server.stop(0);
  }

  @Test
  void createsAndCommitsUsingWebpayPlusRestApi() throws Exception {
    var client = new TransbankWebpayClient(
      new ObjectMapper(),
      "http://127.0.0.1:" + server.getAddress().getPort() + "/",
      "597055555532",
      "secreto"
    );
    var created = client.create("FA1", "s", new BigDecimal("75000"), "http://127.0.0.1:3000/r");
    assertThat(created.token()).isEqualTo("tok123");
    var body = new ObjectMapper().readTree(bodies.get(0));
    assertThat(body.get("buy_order").asText()).isEqualTo("FA1");
    assertThat(body.get("amount").asInt()).isEqualTo(75000);
    assertThat(body.get("return_url").asText()).isEqualTo("http://127.0.0.1:3000/r");

    var result = client.commit("tok123");
    assertThat(result.approved()).isTrue();
    assertThat(result.amount()).isEqualByComparingTo("75000");
    assertThat(result.cardNumber()).isEqualTo("6623");
    assertThat(calls).containsExactly(
      "POST /rswebpaytransaction/api/webpay/v1.2/transactions 597055555532",
      "PUT /rswebpaytransaction/api/webpay/v1.2/transactions/tok123 597055555532"
    );
  }
}
