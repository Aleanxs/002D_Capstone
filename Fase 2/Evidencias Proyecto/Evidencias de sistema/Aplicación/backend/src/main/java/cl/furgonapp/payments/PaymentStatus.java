package cl.furgonapp.payments;

/** Estado del cobro hecho por Webpay al apoderado. */
public enum PaymentStatus {
  PENDIENTE,
  PAGADO,
  RECHAZADO,
  ANULADO,
}
