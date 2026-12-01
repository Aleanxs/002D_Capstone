package cl.furgonapp.payments;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Cliente HTTP de Webpay Plus (API REST v1.2 de Transbank).
 * Por defecto usa el ambiente de integración con las credenciales públicas de prueba.
 */
@Component
public class TransbankWebpayClient implements WebpayClient {

  private static final String PATH = "/rswebpaytransaction/api/webpay/v1.2/transactions";
  private final HttpClient http = HttpClient.newBuilder()
    .connectTimeout(Duration.ofSeconds(10))
    .build();
  private final ObjectMapper json;
  private final String baseUrl, commerceCode, apiKey;

  public TransbankWebpayClient(
    ObjectMapper json,
    @Value("${app.webpay.base-url}") String baseUrl,
    @Value("${app.webpay.commerce-code}") String commerceCode,
    @Value("${app.webpay.api-key}") String apiKey
  ) {
    this.json = json;
    this.baseUrl = baseUrl.replaceAll("/+$", "");
    this.commerceCode = commerceCode;
    this.apiKey = apiKey;
  }

  @Override
  public Created create(String buyOrder, String sessionId, BigDecimal amount, String returnUrl) {
    var body = Map.of(
      "buy_order", buyOrder,
      "session_id", sessionId,
      "amount", amount,
      "return_url", returnUrl
    );
    var n = send("POST", PATH, body);
    return new Created(n.path("token").asText(), n.path("url").asText());
  }

  @Override
  public Result commit(String token) {
    return result(send("PUT", PATH + "/" + token, null));
  }

  @Override
  public Result status(String token) {
    return result(send("GET", PATH + "/" + token, null));
  }

  private Result result(JsonNode n) {
    return new Result(
      text(n, "status"),
      n.hasNonNull("response_code") ? n.get("response_code").asInt() : null,
      n.hasNonNull("amount") ? n.get("amount").decimalValue() : null,
      text(n, "buy_order"),
      text(n, "authorization_code"),
      text(n.path("card_detail"), "card_number"),
      text(n, "payment_type_code"),
      n.hasNonNull("installments_number") ? n.get("installments_number").asInt() : null,
      text(n, "transaction_date")
    );
  }

  private static String text(JsonNode n, String field) {
    return n.hasNonNull(field) ? n.get(field).asText() : null;
  }

  private JsonNode send(String method, String path, Object body) {
    try {
      var request = HttpRequest.newBuilder(URI.create(baseUrl + path))
        .timeout(Duration.ofSeconds(30))
        .header("Tbk-Api-Key-Id", commerceCode)
        .header("Tbk-Api-Key-Secret", apiKey)
        .header("Content-Type", "application/json")
        .method(
          method,
          body == null
            ? HttpRequest.BodyPublishers.noBody()
            : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))
        )
        .build();
      var response = http.send(request, HttpResponse.BodyHandlers.ofString());
      if (response.statusCode() / 100 != 2) throw new WebpayException(
        "Webpay respondió " + response.statusCode() + ": " + response.body(),
        response.statusCode()
      );
      return json.readTree(response.body());
    } catch (WebpayException e) {
      throw e;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new WebpayException("Se interrumpió la conexión con Webpay.", 0);
    } catch (Exception e) {
      throw new WebpayException("No se pudo conectar con Webpay: " + e.getMessage(), 0);
    }
  }
}
