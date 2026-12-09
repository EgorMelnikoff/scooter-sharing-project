ALTER TABLE scooters ADD COLUMN battery_level INTEGER NOT NULL DEFAULT 100;
ALTER TABLE scooters ADD CONSTRAINT chk_scooters_battery_level CHECK (battery_level BETWEEN 0 AND 100);
