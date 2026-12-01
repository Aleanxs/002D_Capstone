package cl.furgonapp.payments;

import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {
  List<Payment> findByGuardianIdOrderByCreatedAtDesc(UUID id);
  List<Payment> findByDriverIdOrderByCreatedAtDesc(UUID id);
  List<Payment> findAllByOrderByCreatedAtDesc();
  List<Payment> findByContractIdAndStatus(UUID contractId, PaymentStatus status);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select p from Payment p where p.token=:token")
  Optional<Payment> lockByToken(@Param("token") String token);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select p from Payment p where p.buyOrder=:buyOrder")
  Optional<Payment> lockByBuyOrder(@Param("buyOrder") String buyOrder);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select p from Payment p where p.driverId=:driverId and p.payoutStatus=:status")
  List<Payment> lockByDriverAndPayout(
    @Param("driverId") UUID driverId,
    @Param("status") PayoutStatus status
  );
}
