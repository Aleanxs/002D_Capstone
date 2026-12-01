package cl.furgonapp.payments;

import cl.furgonapp.shared.Requests;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.*;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class PaymentController {

  private final PaymentService payments;

  public PaymentController(PaymentService payments) {
    this.payments = payments;
  }

  /** Crea la transacción en Webpay y devuelve la URL y el token del formulario de pago. */
  @PostMapping("/payments/webpay")
  @PreAuthorize("hasRole('APODERADO')")
  public PaymentService.Started start(@Valid @RequestBody Requests.PaymentStart b) {
    return payments.start(b);
  }

  /**
   * Webpay redirige aquí el navegador del apoderado (GET o POST de formulario). Es público
   * porque no lleva el token de sesión; solo confirma transacciones creadas por FurgonApp.
   */
  @RequestMapping(
    value = "/payments/webpay/return",
    method = { RequestMethod.GET, RequestMethod.POST }
  )
  public ResponseEntity<Void> webpayReturn(
    @RequestParam(name = "token_ws", required = false) String tokenWs,
    @RequestParam(name = "TBK_TOKEN", required = false) String tbkToken,
    @RequestParam(name = "TBK_ORDEN_COMPRA", required = false) String tbkOrder
  ) {
    String target;
    try {
      target = payments.handleReturn(tokenWs, tbkToken, tbkOrder);
    } catch (RuntimeException e) {
      org.slf4j.LoggerFactory.getLogger(PaymentController.class).error("Error al volver de Webpay", e);
      target = "/apoderado/pagos?resultado=error";
    }
    return ResponseEntity.status(HttpStatus.SEE_OTHER).location(URI.create(target)).build();
  }

  @PutMapping("/payments/payout-account")
  @PreAuthorize("hasRole('FURGONISTA')")
  public void payoutAccount(@Valid @RequestBody Requests.PayoutAccount b) {
    payments.payoutAccount(b);
  }

  @PostMapping("/admin/payouts/{driverId}")
  @PreAuthorize("hasRole('ADMIN')")
  public PaymentService.PayoutResult payout(
    @PathVariable UUID driverId,
    @Valid @RequestBody Requests.PayoutRecord b
  ) {
    return payments.recordPayout(driverId, b);
  }
}
