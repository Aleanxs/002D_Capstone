package cl.furgonapp.shared;

import cl.furgonapp.contracts.*;
import cl.furgonapp.quotes.*;
import java.math.BigDecimal;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Prueba de pago (start.ps1 -PagoPrueba): después de crear las cuentas de presentación,
 * deja un contrato activo entre el apoderado y el furgonista de presentación, para ir
 * directo a "Mis contratos" → "Pagar".
 */
@Component
@Order(20)
@Profile("local")
@ConditionalOnProperty(name = "app.payment-demo.enabled", havingValue = "true")
public class PaymentDemoData implements CommandLineRunner {

  private final Repositories r;

  public PaymentDemoData(Repositories r) {
    this.r = r;
  }

  @Override
  @Transactional
  public void run(String... args) {
    var guardian = r.users().findByEmailIgnoreCase("apoderado" + PresentationData.DOMAIN).orElseThrow(() ->
      new IllegalStateException("La prueba de pago necesita las cuentas de presentación.")
    );
    if (!r.contracts().findByGuardianId(guardian.id).isEmpty()) return;
    var driverUser = r.users().findByEmailIgnoreCase("furgonista" + PresentationData.DOMAIN).orElseThrow();
    var driver = r.drivers().findByUserId(driverUser.id).orElseThrow();
    var vehicle = r.vehicles().findByDriverId(driver.id).orElseThrow();
    var institution = r.savedInstitutions().findByGuardianId(guardian.id).get(0).institutionId;
    var q = new Quote();
    q.guardianId = guardian.id;
    q.driverId = driver.id;
    q.institutionId = institution;
    q.address = "Avenida Macul 1234, Macul · Dirección de prueba";
    q.commune = "Macul";
    q.suggestedPrice = new BigDecimal("75000");
    q.offeredPrice = new BigDecimal("78000");
    q.status = QuoteStatus.ACEPTADA;
    r.quotes().save(q);
    var c = new Contract();
    c.quoteId = q.id;
    c.guardianId = guardian.id;
    c.driverId = driver.id;
    c.vehicleId = vehicle.id;
    c.institutionId = institution;
    c.monthlyPrice = q.offeredPrice;
    r.contracts().save(c);
  }
}
