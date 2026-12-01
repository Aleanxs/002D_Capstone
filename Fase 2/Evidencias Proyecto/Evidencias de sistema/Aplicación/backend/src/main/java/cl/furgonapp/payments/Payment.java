package cl.furgonapp.payments;

import cl.furgonapp.shared.BaseEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Un intento de pago con Webpay. El monto completo entra a la cuenta de la plataforma;
 * commissionAmount queda para FurgonApp y driverAmount se transfiere después al furgonista.
 */
@Entity
@Table(name = "payment")
public class Payment extends BaseEntity {

  @Column(nullable = false)
  public UUID contractId;

  @Column(nullable = false)
  public UUID guardianId;

  @Column(nullable = false)
  public UUID driverId;

  /** Mes pagado (AAAA-MM). Solo se asigna cuando Webpay aprueba el pago. */
  public String period;

  @Column(nullable = false, precision = 12, scale = 0)
  public BigDecimal amount;

  @Column(nullable = false, precision = 5, scale = 2)
  public BigDecimal commissionPercentage;

  @Column(nullable = false, precision = 12, scale = 0)
  public BigDecimal commissionAmount;

  @Column(nullable = false, precision = 12, scale = 0)
  public BigDecimal driverAmount;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  public PaymentStatus status = PaymentStatus.PENDIENTE;

  @Column(nullable = false, unique = true, length = 26)
  public String buyOrder;

  @Column(nullable = false, length = 61)
  public String sessionId;

  @Column(unique = true, length = 100)
  public String token;

  public String authorizationCode;
  public String cardLastDigits;
  public String paymentTypeCode;
  public Integer installmentsNumber;
  public Integer responseCode;
  public Instant transactionDate;
  public Instant paidAt;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  public PayoutStatus payoutStatus = PayoutStatus.NO_APLICA;

  public String payoutReference;
  public Instant payoutAt;
  public UUID payoutBy;
}
