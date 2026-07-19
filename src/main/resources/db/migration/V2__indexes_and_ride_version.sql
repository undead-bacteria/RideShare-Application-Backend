-- RideShare V2: optimistic-lock column on rides + query indexes.
-- Idempotent so it is safe to re-run on a database that was previously
-- auto-created with ddl-auto=update.

-- Optimistic-locking column alongside the @Version mapping on Ride.
ALTER TABLE rides ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;

-- Postgres does NOT auto-create indexes for foreign keys, so the history and
-- matching queries would otherwise sequential-scan. Add the ones we actually
-- filter/sort on.
CREATE INDEX IF NOT EXISTS idx_rides_rider_status
  ON rides (rider_id, status);

CREATE INDEX IF NOT EXISTS idx_rides_driver
  ON rides (driver_id);

-- Backs the nearest-driver matching query (filters on available + location).
CREATE INDEX IF NOT EXISTS idx_drivers_available_location
  ON drivers (available, current_latitude, current_longitude);
