CREATE TABLE dispatches (
    id UUID PRIMARY KEY,
    reference VARCHAR(40) NOT NULL UNIQUE,
    cargo_id UUID NOT NULL REFERENCES cargo_orders(id),
    vehicle_id UUID NOT NULL REFERENCES vehicles(id),
    driver_id UUID NOT NULL REFERENCES drivers(id),
    status VARCHAR(20) NOT NULL DEFAULT 'PLANNED',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    started_at TIMESTAMPTZ,
    ended_at TIMESTAMPTZ,

    CHECK (reference ~ '^[A-Z0-9][A-Z0-9-]{0,39}$'),

    CHECK (
        (status = 'PLANNED' AND started_at IS NULL AND ended_at IS NULL)
        OR
        (status = 'IN_TRANSIT' AND started_at IS NOT NULL AND ended_at IS NULL)
        OR
        (status = 'COMPLETED' AND started_at IS NOT NULL AND ended_at IS NOT NULL)
        OR
        (status = 'CANCELLED' AND started_at IS NULL AND ended_at IS NOT NULL)
    ),

    CHECK (started_at IS NULL OR started_at >= created_at),
    CHECK (ended_at IS NULL OR ended_at >= created_at),
    CHECK (started_at IS NULL OR ended_at IS NULL OR ended_at >= started_at)
);

CREATE UNIQUE INDEX uk_dispatch_active_vehicle
    ON dispatches(vehicle_id)
    WHERE status IN ('PLANNED', 'IN_TRANSIT');

CREATE UNIQUE INDEX uk_dispatch_active_driver
    ON dispatches(driver_id)
    WHERE status IN ('PLANNED', 'IN_TRANSIT');

CREATE UNIQUE INDEX uk_dispatch_cargo
    ON dispatches(cargo_id)
    WHERE status <> 'CANCELLED';

CREATE INDEX idx_dispatch_status ON dispatches(status);

ALTER TABLE cargo_orders
    DROP CONSTRAINT cargo_orders_status_check;

ALTER TABLE cargo_orders
    ADD CONSTRAINT cargo_orders_status_check
    CHECK (status IN ('PENDING', 'READY', 'CANCELLED', 'DELIVERED'));
