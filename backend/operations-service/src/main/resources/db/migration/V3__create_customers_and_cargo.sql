CREATE TABLE customers (
    id UUID PRIMARY KEY,
    customer_code VARCHAR(30) NOT NULL UNIQUE,
    company_name VARCHAR(150) NOT NULL,
    city VARCHAR(100) NOT NULL,
    country_code VARCHAR(2) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CHECK (customer_code ~ '^[A-Z0-9][A-Z0-9-]{0,29}$'),
    CHECK (LENGTH(TRIM(company_name)) > 0),
    CHECK (LENGTH(TRIM(city)) > 0),
    CHECK (country_code ~ '^[A-Z]{2}$'),
    CHECK (status IN ('ACTIVE', 'INACTIVE')),
    CHECK (updated_at >= created_at)
);

CREATE TABLE cargo_orders (
    id UUID PRIMARY KEY,
    reference VARCHAR(40) NOT NULL UNIQUE,
    customer_id UUID NOT NULL REFERENCES customers(id),
    description VARCHAR(300) NOT NULL,
    weight_kg NUMERIC(12,3) NOT NULL,
    origin_city VARCHAR(100) NOT NULL,
    origin_country VARCHAR(2) NOT NULL,
    destination_city VARCHAR(100) NOT NULL,
    destination_country VARCHAR(2) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CHECK (reference ~ '^[A-Z0-9][A-Z0-9-]{0,39}$'),
    CHECK (weight_kg > 0),
    CHECK (LENGTH(TRIM(description)) > 0),
    CHECK (LENGTH(TRIM(origin_city)) > 0),
    CHECK (LENGTH(TRIM(destination_city)) > 0),
    CHECK (origin_country ~ '^[A-Z]{2}$'),
    CHECK (destination_country ~ '^[A-Z]{2}$'),
    CHECK (status IN ('PENDING', 'READY', 'CANCELLED')),
    CHECK (updated_at >= created_at)
);

CREATE INDEX idx_customers_status ON customers(status);
CREATE INDEX idx_cargo_customer ON cargo_orders(customer_id);
CREATE INDEX idx_cargo_status ON cargo_orders(status);
