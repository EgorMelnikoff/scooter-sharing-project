CREATE TABLE parking_zones (
    id UUID PRIMARY KEY,
    name VARCHAR(200) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE scooters (
    id UUID PRIMARY KEY,
    model_name VARCHAR(120) NOT NULL,
    serial_number VARCHAR(32) NOT NULL UNIQUE,
    parking_zone_id UUID NOT NULL REFERENCES parking_zones(id),
    status VARCHAR(32) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX idx_scooters_parking_zone_id ON scooters(parking_zone_id);
