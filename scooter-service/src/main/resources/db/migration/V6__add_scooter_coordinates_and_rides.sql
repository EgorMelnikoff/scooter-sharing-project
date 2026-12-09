ALTER TABLE scooters ADD COLUMN latitude DOUBLE PRECISION NOT NULL DEFAULT 55.7512;
ALTER TABLE scooters ADD COLUMN longitude DOUBLE PRECISION NOT NULL DEFAULT 37.6184;

CREATE TABLE rides (
    id UUID PRIMARY KEY,
    customer_id VARCHAR(200) NOT NULL,
    scooter_id UUID NOT NULL REFERENCES scooters(id),
    started_at TIMESTAMPTZ NOT NULL,
    completed_at TIMESTAMPTZ,
    status VARCHAR(24) NOT NULL CHECK (status IN ('ACTIVE','COMPLETED')),
    version BIGINT NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX uq_active_ride_per_scooter ON rides(scooter_id) WHERE status = 'ACTIVE';
CREATE INDEX idx_rides_customer_started ON rides(customer_id, started_at DESC);
