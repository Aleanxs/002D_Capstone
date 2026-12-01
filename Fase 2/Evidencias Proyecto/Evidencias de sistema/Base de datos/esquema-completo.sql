-- FurgonApp: esquema completo (PostgreSQL). Une las migraciones Flyway V1 a V5 en orden.

-- ===== V1__initial_schema.sql =====
CREATE TABLE app_user (id uuid PRIMARY KEY, created_at timestamp with time zone NOT NULL, updated_at timestamp with time zone NOT NULL, email varchar(255) NOT NULL UNIQUE, password_hash varchar(255) NOT NULL, role varchar(30) NOT NULL CHECK(role IN ('ADMIN','FURGONISTA','APODERADO','COLEGIO')), first_name varchar(255) NOT NULL, last_name varchar(255) NOT NULL, rut varchar(255), phone varchar(255), address varchar(255), active boolean NOT NULL DEFAULT true);
CREATE TABLE driver_profile (id uuid PRIMARY KEY, created_at timestamp with time zone NOT NULL, updated_at timestamp with time zone NOT NULL, user_id uuid NOT NULL UNIQUE REFERENCES app_user(id), status varchar(40) NOT NULL CHECK(status IN ('INCOMPLETO','PENDIENTE_VERIFICACION','APROBADO','RECHAZADO')), photo_id uuid, bio varchar(2000), rejection_reason varchar(255));
CREATE TABLE vehicle (id uuid PRIMARY KEY, created_at timestamp with time zone NOT NULL, updated_at timestamp with time zone NOT NULL, driver_id uuid NOT NULL UNIQUE REFERENCES driver_profile(id), plate varchar(255) NOT NULL UNIQUE, brand varchar(255) NOT NULL, model varchar(255) NOT NULL, manufacture_year integer NOT NULL, color varchar(255) NOT NULL, capacity integer NOT NULL CHECK(capacity BETWEEN 1 AND 60), photo_id uuid);
CREATE TABLE coverage_area (id uuid PRIMARY KEY, created_at timestamp with time zone NOT NULL, updated_at timestamp with time zone NOT NULL, driver_id uuid NOT NULL REFERENCES driver_profile(id), region varchar(255) NOT NULL, commune varchar(255) NOT NULL, geometry_geo_json varchar(10000), latitude double precision, longitude double precision, radius_meters double precision, UNIQUE(driver_id,commune));
CREATE TABLE institution (id uuid PRIMARY KEY, created_at timestamp with time zone NOT NULL, updated_at timestamp with time zone NOT NULL, owner_id uuid NOT NULL UNIQUE REFERENCES app_user(id), name varchar(255) NOT NULL, rbd varchar(255), address varchar(255), region varchar(255), commune varchar(255), phone varchar(255), email varchar(255), description varchar(2000), logo_id uuid, primary_color varchar(255) NOT NULL, secondary_color varchar(255) NOT NULL);
CREATE TABLE driver_institution (id uuid PRIMARY KEY, created_at timestamp with time zone NOT NULL, updated_at timestamp with time zone NOT NULL, driver_id uuid NOT NULL REFERENCES driver_profile(id), institution_id uuid NOT NULL REFERENCES institution(id), UNIQUE(driver_id,institution_id));
CREATE TABLE guardian_institution (id uuid PRIMARY KEY, created_at timestamp with time zone NOT NULL, updated_at timestamp with time zone NOT NULL, guardian_id uuid NOT NULL REFERENCES app_user(id), institution_id uuid NOT NULL REFERENCES institution(id), UNIQUE(guardian_id,institution_id));
CREATE TABLE driver_document (id uuid PRIMARY KEY, created_at timestamp with time zone NOT NULL, updated_at timestamp with time zone NOT NULL, driver_id uuid NOT NULL REFERENCES driver_profile(id), type varchar(40) NOT NULL CHECK(type IN ('LICENCIA','ANTECEDENTES','HABILITACION_MENORES','FOTO_CONDUCTOR','FOTO_VEHICULO')), status varchar(30) NOT NULL CHECK(status IN ('PENDIENTE','APROBADO','RECHAZADO')), filename varchar(255) NOT NULL, content_type varchar(255) NOT NULL, content bytea NOT NULL, review_note varchar(255), UNIQUE(driver_id,type));
CREATE TABLE media_asset (id uuid PRIMARY KEY, created_at timestamp with time zone NOT NULL, updated_at timestamp with time zone NOT NULL, owner_id uuid NOT NULL REFERENCES app_user(id), content_type varchar(255) NOT NULL, content bytea NOT NULL);
CREATE TABLE quote (id uuid PRIMARY KEY, created_at timestamp with time zone NOT NULL, updated_at timestamp with time zone NOT NULL, guardian_id uuid NOT NULL REFERENCES app_user(id), driver_id uuid NOT NULL REFERENCES driver_profile(id), institution_id uuid NOT NULL REFERENCES institution(id), address varchar(255) NOT NULL, commune varchar(255) NOT NULL, suggested_price numeric(12,0) NOT NULL CHECK(suggested_price > 0), offered_price numeric(12,0) CHECK(offered_price > 0), status varchar(40) NOT NULL CHECK(status IN ('SOLICITADA','EN_REVISION','OFERTA_ENVIADA','ACEPTADA','RECHAZADA','CANCELADA')));
CREATE TABLE transport_contract (id uuid PRIMARY KEY, created_at timestamp with time zone NOT NULL, updated_at timestamp with time zone NOT NULL, quote_id uuid NOT NULL UNIQUE REFERENCES quote(id), guardian_id uuid NOT NULL REFERENCES app_user(id), driver_id uuid NOT NULL REFERENCES driver_profile(id), vehicle_id uuid NOT NULL REFERENCES vehicle(id), institution_id uuid NOT NULL REFERENCES institution(id), student_id uuid, monthly_price numeric(12,0) NOT NULL CHECK(monthly_price > 0), status varchar(30) NOT NULL CHECK(status IN ('ACTIVO','CANCELADO')));
CREATE TABLE notification (id uuid PRIMARY KEY, created_at timestamp with time zone NOT NULL, updated_at timestamp with time zone NOT NULL, user_id uuid NOT NULL REFERENCES app_user(id), title varchar(255) NOT NULL, message varchar(2000) NOT NULL, quote_id uuid REFERENCES quote(id), read boolean NOT NULL DEFAULT false);
CREATE INDEX idx_contract_vehicle_status ON transport_contract(vehicle_id,status);
CREATE INDEX idx_quote_guardian ON quote(guardian_id);
CREATE INDEX idx_quote_driver ON quote(driver_id);
CREATE INDEX idx_notification_user ON notification(user_id);
CREATE INDEX idx_coverage_commune ON coverage_area(commune);

-- ===== V2__normalized_email.sql =====
UPDATE app_user SET email = LOWER(TRIM(email));
ALTER TABLE app_user ADD CONSTRAINT ck_user_email_normalized CHECK (email = LOWER(TRIM(email)));

-- ===== V3__institution_location.sql =====
-- Existing institutions remain intact until their owner confirms their location.
ALTER TABLE institution ADD COLUMN place_id varchar(255);
ALTER TABLE institution ADD COLUMN latitude double precision;
ALTER TABLE institution ADD COLUMN longitude double precision;
ALTER TABLE institution ADD CONSTRAINT institution_location_valid CHECK (
  (place_id IS NULL AND latitude IS NULL AND longitude IS NULL) OR
  (place_id IS NOT NULL AND latitude BETWEEN -90 AND 90 AND longitude BETWEEN -180 AND 180
   AND latitude IS NOT NULL AND longitude IS NOT NULL)
);

-- ===== V4__driver_territory.sql =====
CREATE TABLE driver_territory_point (
  driver_id UUID NOT NULL REFERENCES driver_profile(id) ON DELETE CASCADE,
  point_order INTEGER NOT NULL,
  latitude DOUBLE PRECISION NOT NULL CHECK (latitude BETWEEN -90 AND 90),
  longitude DOUBLE PRECISION NOT NULL CHECK (longitude BETWEEN -180 AND 180),
  PRIMARY KEY (driver_id, point_order)
);
ALTER TABLE quote ADD COLUMN pickup_latitude DOUBLE PRECISION;
ALTER TABLE quote ADD COLUMN pickup_longitude DOUBLE PRECISION;

-- ===== V5__webpay_payments.sql =====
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
