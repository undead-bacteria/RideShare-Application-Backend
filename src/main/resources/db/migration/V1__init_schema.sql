-- RideShare initial schema
-- Idempotent so it is safe on a database that was previously auto-created with
-- ddl-auto=update (CREATE TABLE IF NOT EXISTS is a no-op when tables exist).

CREATE TABLE IF NOT EXISTS users (
  id         BIGSERIAL PRIMARY KEY,
  full_name  VARCHAR(255) NOT NULL,
  email      VARCHAR(255) NOT NULL UNIQUE,
  password   VARCHAR(255) NOT NULL,
  phone      VARCHAR(255) NOT NULL,
  role       VARCHAR(255) NOT NULL,
  enabled    BOOLEAN      NOT NULL,
  created_at TIMESTAMP,
  updated_at TIMESTAMP
);

CREATE TABLE IF NOT EXISTS drivers (
  id                BIGSERIAL PRIMARY KEY,
  user_id           BIGINT        NOT NULL UNIQUE,
  vehicle_model     VARCHAR(255)  NOT NULL,
  vehicle_plate     VARCHAR(255)  NOT NULL,
  vehicle_color     VARCHAR(255)  NOT NULL,
  license_number    VARCHAR(255)  NOT NULL,
  available         BOOLEAN       NOT NULL,
  current_latitude  DOUBLE PRECISION,
  current_longitude DOUBLE PRECISION,
  lastlocation_update TIMESTAMP,
  rating            DOUBLE PRECISION,
  total_rides       INTEGER,
  created_at        TIMESTAMP
);

CREATE TABLE IF NOT EXISTS rides (
  id               BIGSERIAL PRIMARY KEY,
  rider_id         BIGINT,
  driver_id        BIGINT,
  pickup_latitude  DOUBLE PRECISION NOT NULL,
  pickup_longitude DOUBLE PRECISION NOT NULL,
  pickup_address   VARCHAR(255),
  drop_latitude    DOUBLE PRECISION NOT NULL,
  drop_longitude   DOUBLE PRECISION NOT NULL,
  drop_address     VARCHAR(255)     NOT NULL,
  distance_km      DOUBLE PRECISION,
  status           VARCHAR(255)     NOT NULL,
  requested_at     TIMESTAMP,
  accepted_at      TIMESTAMP,
  started_at       TIMESTAMP,
  completed_at     TIMESTAMP,
  cancelled_at     TIMESTAMP
);

CREATE TABLE IF NOT EXISTS payments (
  id               BIGSERIAL PRIMARY KEY,
  ride_id          BIGINT        NOT NULL UNIQUE,
  amount           DOUBLE PRECISION NOT NULL,
  base_fare        DOUBLE PRECISION,
  distance_fare    DOUBLE PRECISION,
  distance_km      DOUBLE PRECISION,
  status           VARCHAR(255)  NOT NULL,
  transaction_id   VARCHAR(255),
  payment_method   VARCHAR(255),
  created_at       TIMESTAMP,
  processed_at     TIMESTAMP
);

-- Optimistic-locking column added alongside the @Version mapping on Driver.
ALTER TABLE drivers ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;

-- Foreign keys (guarded so they don't error on a pre-existing ddl-auto=update DB).
DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_drivers_user') THEN
    ALTER TABLE drivers ADD CONSTRAINT fk_drivers_user FOREIGN KEY (user_id) REFERENCES users (id);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_rides_rider') THEN
    ALTER TABLE rides ADD CONSTRAINT fk_rides_rider FOREIGN KEY (rider_id) REFERENCES users (id);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_rides_driver') THEN
    ALTER TABLE rides ADD CONSTRAINT fk_rides_driver FOREIGN KEY (driver_id) REFERENCES drivers (id);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_payments_ride') THEN
    ALTER TABLE payments ADD CONSTRAINT fk_payments_ride FOREIGN KEY (ride_id) REFERENCES rides (id);
  END IF;
END $$;
