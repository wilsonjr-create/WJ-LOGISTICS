CREATE TABLE vehicles (
    id UUID PRIMARY KEY,
    license_plate VARCHAR(20) NOT NULL,
    manufacturer VARCHAR(100) NOT NULL,
    model VARCHAR(100) NOT NULL,
    manufacturing_year INTEGER NOT NULL,
    type VARCHAR(30) NOT NULL,
    load_capacity_kg NUMERIC NOT NULL,
    mileage BIGINT NOT NULL DEFAULT 0,
    status VARCHAR(30) NOT NULL DEFAULT 'AVAILABLE',
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,

    CONSTRAINT uk_vehicles_license_plate
        UNIQUE (license_plate),

    CONSTRAINT chk_vehicles_license_plate
        CHECK (
            LENGTH(TRIM(license_plate)) > 0
            AND license_plate = UPPER(TRIM(license_plate))
        ),

    CONSTRAINT chk_vehicles_manufacturer
        CHECK (LENGTH(TRIM(manufacturer)) > 0),

    CONSTRAINT chk_vehicles_model
        CHECK (LENGTH(TRIM(model)) > 0),

    CONSTRAINT chk_vehicles_manufacturing_year
        CHECK (manufacturing_year >= 1900),

    CONSTRAINT chk_vehicles_load_capacity
        CHECK (
            load_capacity_kg >= 0
            AND load_capacity_kg < 'Infinity'::NUMERIC
        ),

    CONSTRAINT chk_vehicles_mileage
        CHECK (mileage >= 0),

    CONSTRAINT chk_vehicles_type
        CHECK (type IN (
            'TRUCK',
            'SEMI_TRAILER',
            'VAN',
            'PICKUP',
            'CAR',
            'MOTORCYCLE'
        )),

    CONSTRAINT chk_vehicles_status
        CHECK (status IN (
            'AVAILABLE',
            'IN_TRANSIT',
            'IN_MAINTENANCE',
            'OUT_OF_SERVICE',
            'INACTIVE'
        )),

    CONSTRAINT chk_vehicles_timestamps
        CHECK (updated_at >= created_at)
);

CREATE INDEX idx_vehicles_status ON vehicles (status);

CREATE INDEX idx_vehicles_type ON vehicles (type);

CREATE INDEX idx_vehicles_created_at ON vehicles (created_at);
