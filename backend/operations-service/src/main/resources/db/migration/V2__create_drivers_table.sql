CREATE TABLE drivers (
    id UUID PRIMARY KEY,
    employee_code VARCHAR(30) NOT NULL UNIQUE,
    full_name VARCHAR(150) NOT NULL,
    license_category VARCHAR(10) NOT NULL,
    license_expires_on DATE NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'AVAILABLE',
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_drivers_employee_code CHECK (
        employee_code ~ '^[A-Z0-9][A-Z0-9-]{0,29}$'
    ),

    CONSTRAINT chk_drivers_name CHECK (
        LENGTH(TRIM(full_name)) > 0
    ),

    CONSTRAINT chk_drivers_license_category CHECK (
        license_category IN ('B', 'C1', 'C1E', 'C', 'CE')
    ),

    CONSTRAINT chk_drivers_status CHECK (
        status IN ('AVAILABLE', 'UNAVAILABLE', 'INACTIVE')
    ),

    CONSTRAINT chk_drivers_timestamps CHECK (
        updated_at >= created_at
    )
);

CREATE INDEX idx_drivers_status ON drivers(status);
CREATE INDEX idx_drivers_license_expiry ON drivers(license_expires_on);