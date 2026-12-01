-- Pagos con Webpay Plus: el apoderado paga a la plataforma, que retiene una comisión
-- y liquida después el monto neto al furgonista (transferencia interna registrada por el administrador).
ALTER TABLE driver_profile ADD COLUMN payout_bank varchar(100);
ALTER TABLE driver_profile ADD COLUMN payout_account_type varchar(40);
ALTER TABLE driver_profile ADD COLUMN payout_account_number varchar(30);
ALTER TABLE driver_profile ADD COLUMN payout_holder_name varchar(150);
ALTER TABLE driver_profile ADD COLUMN payout_holder_rut varchar(20);
ALTER TABLE driver_profile ADD COLUMN payout_email varchar(255);

CREATE TABLE payment (
  id uuid PRIMARY KEY,
  created_at timestamp with time zone NOT NULL,
  updated_at timestamp with time zone NOT NULL,
  contract_id uuid NOT NULL REFERENCES transport_contract(id),
  guardian_id uuid NOT NULL REFERENCES app_user(id),
  driver_id uuid NOT NULL REFERENCES driver_profile(id),
  period varchar(7),
  amount numeric(12,0) NOT NULL CHECK (amount > 0),
  commission_percentage numeric(5,2) NOT NULL CHECK (commission_percentage BETWEEN 0 AND 100),
  commission_amount numeric(12,0) NOT NULL CHECK (commission_amount >= 0),
  driver_amount numeric(12,0) NOT NULL CHECK (driver_amount >= 0),
  status varchar(20) NOT NULL CHECK (status IN ('PENDIENTE','PAGADO','RECHAZADO','ANULADO')),
  buy_order varchar(26) NOT NULL UNIQUE,
  session_id varchar(61) NOT NULL,
  token varchar(100) UNIQUE,
  authorization_code varchar(20),
  card_last_digits varchar(4),
  payment_type_code varchar(4),
  installments_number integer,
  response_code integer,
  transaction_date timestamp with time zone,
  paid_at timestamp with time zone,
  payout_status varchar(20) NOT NULL CHECK (payout_status IN ('NO_APLICA','POR_PAGAR','PAGADO')),
  payout_reference varchar(255),
  payout_at timestamp with time zone,
  payout_by uuid REFERENCES app_user(id),
  CHECK (commission_amount + driver_amount = amount)
);
-- Un mes de un contrato solo puede quedar pagado una vez (los pagos pendientes o fallidos no tienen periodo).
CREATE UNIQUE INDEX ux_payment_contract_period ON payment(contract_id, period);
CREATE INDEX idx_payment_guardian ON payment(guardian_id);
CREATE INDEX idx_payment_driver_payout ON payment(driver_id, payout_status);
