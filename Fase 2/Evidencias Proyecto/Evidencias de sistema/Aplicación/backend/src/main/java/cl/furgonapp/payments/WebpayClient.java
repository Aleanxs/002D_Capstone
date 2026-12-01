package cl.furgonapp.payments;

import java.math.BigDecimal;

/** Operaciones de Webpay Plus que usa FurgonApp. En pruebas se reemplaza por un falso. */
public interface WebpayClient {
  record Created(String token, String url) {}

  record Result(
    String status,
    Integer responseCode,
    BigDecimal amount,
    String buyOrder,
    String authorizationCode,
    String cardNumber,
    String paymentTypeCode,
    Integer installmentsNumber,
    String transactionDate
  ) {
    public boolean approved() {
      return "AUTHORIZED".equals(status) && Integer.valueOf(0).equals(responseCode);
    }
  }

  Created create(String buyOrder, String sessionId, BigDecimal amount, String returnUrl);

  /** Confirma la transacción. Debe llamarse una sola vez al volver de Webpay. */
  Result commit(String token);

  /** Consulta el estado (por ejemplo si commit falló por un corte de red). */
  Result status(String token);

  class WebpayException extends RuntimeException {
    public final int httpStatus;

    public WebpayException(String message, int httpStatus) {
      super(message);
      this.httpStatus = httpStatus;
    }
  }
}
