package cl.furgonapp.payments;

import cl.furgonapp.auth.CurrentUser;
import cl.furgonapp.contracts.*;
import cl.furgonapp.drivers.DriverProfile;
import cl.furgonapp.notifications.NotificationService;
import cl.furgonapp.shared.*;
import cl.furgonapp.users.Role;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.*;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cobro con Webpay Plus. El apoderado paga el valor mensual completo a la cuenta de FurgonApp.
 * Al aprobarse se separa la comisión de la plataforma y el monto neto queda "por pagar" al
 * furgonista, que el administrador liquida después por transferencia.
 */
@Service
@Transactional
public class PaymentService {

  public static final ZoneId ZONE = ZoneId.of("America/Santiago");
  public static final String RETURN_PATH = "/api/payments/webpay/return";
  private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

  private final Repositories r;
  private final PaymentRepository payments;
  private final CurrentUser actor;
  private final WebpayClient webpay;
  private final NotificationService notifications;
  private final BigDecimal commissionPercentage;
  private final String frontendUrl;
  private final String returnBaseUrl;

  public PaymentService(
    Repositories r,
    PaymentRepository payments,
    CurrentUser actor,
    WebpayClient webpay,
    NotificationService notifications,
    @Value("${app.payments.commission-percentage}") BigDecimal commission,
    @Value("${app.cors-origin}") String frontendUrl,
    @Value("${app.webpay.return-base-url:}") String returnBaseUrl
  ) {
    this.r = r;
    this.payments = payments;
    this.actor = actor;
    this.webpay = webpay;
    this.notifications = notifications;
    if (
      commission.signum() < 0 || commission.compareTo(new BigDecimal("100")) > 0
    ) throw new IllegalArgumentException(
      "PLATFORM_COMMISSION_PERCENTAGE debe estar entre 0 y 100."
    );
    this.commissionPercentage = commission;
    this.frontendUrl = trim(frontendUrl);
    this.returnBaseUrl = trim(returnBaseUrl);
  }

  private static String trim(String url) {
    return url == null ? "" : url.trim().replaceAll("/+$", "");
  }

  public BigDecimal commissionPercentage() {
    return commissionPercentage;
  }

  public record Started(UUID paymentId, String url, String token) {}

  /** Comisión redondeada al peso (CLP no tiene decimales). */
  public BigDecimal commission(BigDecimal amount) {
    return amount
      .multiply(commissionPercentage)
      .divide(new BigDecimal("100"), 0, RoundingMode.HALF_UP);
  }

  public Started start(Requests.PaymentStart b) {
    actor.role(Role.APODERADO);
    var c = r.contracts().findById(b.contractId()).orElseThrow(ApiException::missing);
    actor.owner(c.guardianId);
    if (c.status != ContractStatus.ACTIVO) throw ApiException.conflict(
      "Solo se pueden pagar contratos activos."
    );
    var p = new Payment();
    p.contractId = c.id;
    p.guardianId = c.guardianId;
    p.driverId = c.driverId;
    p.amount = c.monthlyPrice;
    p.commissionPercentage = commissionPercentage;
    p.commissionAmount = commission(c.monthlyPrice);
    p.driverAmount = c.monthlyPrice.subtract(p.commissionAmount);
    // Orden de compra: máximo 26 caracteres, única por transacción.
    p.buyOrder = "FA" + p.id.toString().replace("-", "").substring(0, 24).toUpperCase();
    p.sessionId = c.guardianId.toString().replace("-", "");
    // save() hace merge (el id ya viene asignado): se sigue trabajando con la copia administrada.
    p = payments.saveAndFlush(p);
    WebpayClient.Created created;
    try {
      created = webpay.create(p.buyOrder, p.sessionId, p.amount, returnUrl(b.origin()));
    } catch (WebpayClient.WebpayException e) {
      log.warn("Webpay create falló para {}: {}", p.buyOrder, e.getMessage());
      // La excepción deshace la transacción: el intento no queda registrado.
      throw new ApiException(
        org.springframework.http.HttpStatus.BAD_GATEWAY,
        "Webpay no está disponible en este momento. Intenta nuevamente."
      );
    }
    p.token = created.token();
    return new Started(p.id, created.url(), created.token());
  }

  /**
   * La URL de retorno debe ser alcanzable por el navegador del apoderado. El frontend reenvía
   * /api al backend, así que se usa el mismo origen desde el que se pagó (si es uno permitido).
   */
  String returnUrl(String origin) {
    if (!returnBaseUrl.isEmpty()) return returnBaseUrl + RETURN_PATH;
    var o = trim(origin);
    var allowed = new HashSet<>(List.of(frontendUrl, "http://127.0.0.1:3000", "http://localhost:3000"));
    return (allowed.contains(o) ? o : frontendUrl) + RETURN_PATH;
  }

  /**
   * Vuelta desde Webpay. Devuelve la ruta del frontend a la que se redirige al apoderado.
   * - token_ws solo: el apoderado terminó el formulario, se confirma (commit).
   * - TBK_TOKEN (con o sin token_ws): el apoderado anuló o hubo un error en el formulario.
   * - Solo TBK_ORDEN_COMPRA: se agotó el tiempo del formulario.
   */
  public String handleReturn(String tokenWs, String tbkToken, String tbkOrder) {
    Optional<Payment> found;
    if (tbkToken != null && !tbkToken.isBlank()) {
      found = payments.lockByToken(tbkToken);
      found.filter(p -> p.status == PaymentStatus.PENDIENTE).ifPresent(p ->
        p.status = PaymentStatus.ANULADO
      );
      return redirect(found, "anulado");
    }
    if (tokenWs == null || tokenWs.isBlank()) {
      found = tbkOrder == null ? Optional.empty() : payments.lockByBuyOrder(tbkOrder);
      found.filter(p -> p.status == PaymentStatus.PENDIENTE).ifPresent(p ->
        p.status = PaymentStatus.ANULADO
      );
      return redirect(found, "anulado");
    }
    found = payments.lockByToken(tokenWs);
    if (found.isEmpty()) return redirect(found, "error");
    var p = found.get();
    if (p.status != PaymentStatus.PENDIENTE) return redirect(found, result(p));
    WebpayClient.Result res;
    try {
      res = webpay.commit(tokenWs);
    } catch (WebpayClient.WebpayException e) {
      log.warn("Webpay commit falló para {}: {}", p.buyOrder, e.getMessage());
      try {
        res = webpay.status(tokenWs);
      } catch (WebpayClient.WebpayException e2) {
        log.warn("Webpay status falló para {}: {}", p.buyOrder, e2.getMessage());
        return redirect(found, "error");
      }
    }
    apply(p, res);
    return redirect(found, result(p));
  }

  private void apply(Payment p, WebpayClient.Result res) {
    p.responseCode = res.responseCode();
    p.authorizationCode = res.authorizationCode();
    p.cardLastDigits = res.cardNumber() == null
      ? null
      : res.cardNumber().substring(Math.max(0, res.cardNumber().length() - 4));
    p.paymentTypeCode = res.paymentTypeCode();
    p.installmentsNumber = res.installmentsNumber();
    if (res.transactionDate() != null) try {
      p.transactionDate = Instant.parse(res.transactionDate());
    } catch (DateTimeException ignored) {}
    boolean matches =
      res.amount() != null &&
      res.amount().compareTo(p.amount) == 0 &&
      p.buyOrder.equals(res.buyOrder());
    if (!res.approved() || !matches) {
      if (res.approved()) log.error(
        "Webpay aprobó {} con datos distintos a los enviados; revisar manualmente.",
        p.buyOrder
      );
      p.status = PaymentStatus.RECHAZADO;
      return;
    }
    // Se bloquea el contrato para asignar el mes sin carreras entre dos pagos simultáneos.
    var c = r.contracts().lockById(p.contractId).orElseThrow();
    p.period = nextPeriod(c).toString();
    p.status = PaymentStatus.PAGADO;
    p.paidAt = Instant.now();
    p.payoutStatus = PayoutStatus.POR_PAGAR;
    var month = monthName(p.period);
    notifications.send(
      p.guardianId,
      "Pago aprobado",
      "Pagaste $" + p.amount + " de " + month + " con Webpay.",
      c.quoteId
    );
    var driver = r.drivers().findById(p.driverId).orElseThrow();
    notifications.send(
      driver.userId,
      "Pago recibido de un apoderado",
      "Se pagó " + month + ". Te transferiremos $" + p.driverAmount +
      " (descontada la comisión de $" + p.commissionAmount + ").",
      c.quoteId
    );
  }

  private static String result(Payment p) {
    return switch (p.status) {
      case PAGADO -> "aprobado";
      case RECHAZADO -> "rechazado";
      case ANULADO -> "anulado";
      case PENDIENTE -> "error";
    };
  }

  private static String redirect(Optional<Payment> p, String result) {
    return "/apoderado/pagos?resultado=" + result + p.map(x -> "&pago=" + x.id).orElse("");
  }

  public Optional<String> lastPaidPeriod(UUID contractId) {
    return payments
      .findByContractIdAndStatus(contractId, PaymentStatus.PAGADO)
      .stream()
      .map(p -> p.period)
      .filter(Objects::nonNull)
      .max(Comparator.naturalOrder());
  }

  /** El primer mes es el de inicio del contrato; luego, el siguiente al último pagado. */
  public YearMonth nextPeriod(Contract c) {
    return lastPaidPeriod(c.id)
      .map(x -> YearMonth.parse(x).plusMonths(1))
      .orElse(YearMonth.from(c.createdAt.atZone(ZONE)));
  }

  public static String monthName(String period) {
    var m = YearMonth.parse(period);
    var name = m.getMonth().getDisplayName(java.time.format.TextStyle.FULL, new Locale("es", "CL"));
    return name + " " + m.getYear();
  }

  // ---------- Furgonista: cuenta para recibir transferencias ----------

  public void payoutAccount(Requests.PayoutAccount b) {
    actor.role(Role.FURGONISTA);
    var d = r.drivers().findByUserId(actor.get().id).orElseThrow(ApiException::missing);
    d.payoutBank = b.bank().trim();
    d.payoutAccountType = b.accountType().trim();
    d.payoutAccountNumber = b.accountNumber().trim();
    d.payoutHolderName = b.holderName().trim();
    d.payoutHolderRut = b.holderRut().trim().toUpperCase();
    d.payoutEmail = b.email().trim();
  }

  public record AccountView(
    String bank,
    String accountType,
    String accountNumber,
    String holderName,
    String holderRut,
    String email
  ) {}

  public static AccountView account(DriverProfile d) {
    if (d.payoutAccountNumber == null) return null;
    return new AccountView(
      d.payoutBank,
      d.payoutAccountType,
      d.payoutAccountNumber,
      d.payoutHolderName,
      d.payoutHolderRut,
      d.payoutEmail
    );
  }

  // ---------- Administrador: liquidación interna ----------

  public record PayoutResult(int payments, BigDecimal total) {}

  /** Marca como transferidos todos los pagos pendientes de liquidar de un furgonista. */
  public PayoutResult recordPayout(UUID driverId, Requests.PayoutRecord b) {
    actor.role(Role.ADMIN);
    var admin = actor.get();
    var d = r.drivers().findById(driverId).orElseThrow(ApiException::missing);
    var pending = payments.lockByDriverAndPayout(driverId, PayoutStatus.POR_PAGAR);
    if (pending.isEmpty()) throw ApiException.conflict(
      "Este furgonista no tiene montos pendientes de pago."
    );
    var total = BigDecimal.ZERO;
    var now = Instant.now();
    for (var p : pending) {
      p.payoutStatus = PayoutStatus.PAGADO;
      p.payoutReference = b.reference().trim();
      p.payoutAt = now;
      p.payoutBy = admin.id;
      total = total.add(p.driverAmount);
    }
    notifications.send(
      d.userId,
      "Transferencia realizada",
      "FurgonApp te transfirió $" + total + " (" + pending.size() +
      " pago(s)). Referencia: " + b.reference().trim(),
      null
    );
    return new PayoutResult(pending.size(), total);
  }

  // ---------- Vistas para el panel ----------

  public record PaymentView(
    UUID id,
    UUID contractId,
    UUID driverId,
    String period,
    BigDecimal amount,
    BigDecimal commissionPercentage,
    BigDecimal commissionAmount,
    BigDecimal driverAmount,
    PaymentStatus status,
    PayoutStatus payoutStatus,
    String payoutReference,
    Instant payoutAt,
    String buyOrder,
    String authorizationCode,
    String cardLastDigits,
    Instant paidAt,
    Instant createdAt,
    String guardianName,
    String driverName,
    String institutionName
  ) {}

  @Transactional(readOnly = true)
  public PaymentView view(Payment p) {
    var g = r.users().findById(p.guardianId).orElseThrow();
    var d = r.drivers().findById(p.driverId).orElseThrow();
    var du = r.users().findById(d.userId).orElseThrow();
    var c = r.contracts().findById(p.contractId).orElseThrow();
    var i = r.institutions().findById(c.institutionId).orElseThrow();
    return new PaymentView(
      p.id,
      p.contractId,
      p.driverId,
      p.period,
      p.amount,
      p.commissionPercentage,
      p.commissionAmount,
      p.driverAmount,
      p.status,
      p.payoutStatus,
      p.payoutReference,
      p.payoutAt,
      p.buyOrder,
      p.authorizationCode,
      p.cardLastDigits,
      p.paidAt,
      p.createdAt,
      g.firstName + " " + g.lastName,
      du.firstName + " " + du.lastName,
      i.name
    );
  }

  public record PayoutSummary(
    UUID driverId,
    String driverName,
    AccountView account,
    long pendingCount,
    BigDecimal pendingAmount,
    BigDecimal paidOutAmount,
    BigDecimal commissionAmount
  ) {}

  @Transactional(readOnly = true)
  public List<PayoutSummary> payoutSummaries() {
    var byDriver = new LinkedHashMap<UUID, List<Payment>>();
    for (var p : payments.findAllByOrderByCreatedAtDesc()) if (
      p.status == PaymentStatus.PAGADO
    ) byDriver.computeIfAbsent(p.driverId, k -> new ArrayList<>()).add(p);
    return byDriver
      .entrySet()
      .stream()
      .map(e -> {
        var d = r.drivers().findById(e.getKey()).orElseThrow();
        var u = r.users().findById(d.userId).orElseThrow();
        var list = e.getValue();
        return new PayoutSummary(
          d.id,
          u.firstName + " " + u.lastName,
          account(d),
          list.stream().filter(p -> p.payoutStatus == PayoutStatus.POR_PAGAR).count(),
          sum(list, PayoutStatus.POR_PAGAR),
          sum(list, PayoutStatus.PAGADO),
          list.stream().map(p -> p.commissionAmount).reduce(BigDecimal.ZERO, BigDecimal::add)
        );
      })
      .toList();
  }

  private static BigDecimal sum(List<Payment> list, PayoutStatus s) {
    return list
      .stream()
      .filter(p -> p.payoutStatus == s)
      .map(p -> p.driverAmount)
      .reduce(BigDecimal.ZERO, BigDecimal::add);
  }

  @Transactional(readOnly = true)
  public List<PaymentView> forGuardian(UUID id) {
    return payments.findByGuardianIdOrderByCreatedAtDesc(id).stream().map(this::view).toList();
  }

  @Transactional(readOnly = true)
  public List<PaymentView> forDriver(UUID id) {
    return payments
      .findByDriverIdOrderByCreatedAtDesc(id)
      .stream()
      .filter(p -> p.status == PaymentStatus.PAGADO)
      .map(this::view)
      .toList();
  }

  @Transactional(readOnly = true)
  public List<PaymentView> all() {
    return payments.findAllByOrderByCreatedAtDesc().stream().map(this::view).toList();
  }
}
