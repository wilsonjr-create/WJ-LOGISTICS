package com.wjlogistics.backend.customers;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class CustomerRepository {

    private final JdbcTemplate jdbc;

    private static final RowMapper<Customer> MAPPER = (row, index) ->
            new Customer(
                    row.getObject("id", UUID.class),
                    row.getString("customer_code"),
                    row.getString("company_name"),
                    row.getString("city"),
                    row.getString("country_code"),
                    Customer.Status.valueOf(row.getString("status")),
                    row.getTimestamp("created_at").toInstant(),
                    row.getTimestamp("updated_at").toInstant()
            );

    public CustomerRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Customer> create(
            String code, String name, String city, String country
    ) {
        return jdbc.query("""
                INSERT INTO customers
                    (id, customer_code, company_name, city, country_code)
                VALUES (?, ?, ?, ?, ?)
                ON CONFLICT (customer_code) DO NOTHING
                RETURNING *
                """,
                MAPPER,
                UUID.randomUUID(),
                code.toUpperCase(Locale.ROOT),
                name.strip(),
                city.strip(),
                country.toUpperCase(Locale.ROOT)
        ).stream().findFirst();
    }

    public List<Customer> findAll() {
        return jdbc.query(
                "SELECT * FROM customers ORDER BY customer_code",
                MAPPER
        );
    }

    public Optional<Customer> findById(UUID id) {
        return jdbc.query(
                "SELECT * FROM customers WHERE id = ?",
                MAPPER, id
        ).stream().findFirst();
    }

    public Optional<Customer> lockById(UUID id) {
        return jdbc.query(
                "SELECT * FROM customers WHERE id = ? FOR SHARE",
                MAPPER, id
        ).stream().findFirst();
    }

    public Optional<Customer> updateStatus(UUID id, Customer.Status status) {
        return jdbc.query("""
                UPDATE customers
                SET status = ?,
                    updated_at = GREATEST(updated_at, clock_timestamp())
                WHERE id = ?
                RETURNING *
                """,
                MAPPER, status.name(), id
        ).stream().findFirst();
    }
}
