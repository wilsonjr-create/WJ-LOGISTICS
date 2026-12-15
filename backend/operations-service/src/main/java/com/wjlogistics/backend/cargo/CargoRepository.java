package com.wjlogistics.backend.cargo;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class CargoRepository {

    private final JdbcTemplate jdbc;

    private static final RowMapper<Cargo> MAPPER = (row, index) ->
            new Cargo(
                    row.getObject("id", UUID.class),
                    row.getString("reference"),
                    row.getObject("customer_id", UUID.class),
                    row.getString("description"),
                    row.getBigDecimal("weight_kg"),
                    row.getString("origin_city"),
                    row.getString("origin_country"),
                    row.getString("destination_city"),
                    row.getString("destination_country"),
                    Cargo.Status.valueOf(row.getString("status")),
                    row.getTimestamp("created_at").toInstant(),
                    row.getTimestamp("updated_at").toInstant()
            );

    public CargoRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Cargo> create(CargoRegistration request) {
        return jdbc.query("""
                INSERT INTO cargo_orders (
                    id, reference, customer_id, description, weight_kg,
                    origin_city, origin_country,
                    destination_city, destination_country
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (reference) DO NOTHING
                RETURNING *
                """,
                MAPPER,
                UUID.randomUUID(),
                request.reference().toUpperCase(Locale.ROOT),
                request.customerId(),
                request.description().strip(),
                request.weightKg(),
                request.originCity().strip(),
                request.originCountry().toUpperCase(Locale.ROOT),
                request.destinationCity().strip(),
                request.destinationCountry().toUpperCase(Locale.ROOT)
        ).stream().findFirst();
    }

    public List<Cargo> findAll() {
        return jdbc.query(
                "SELECT * FROM cargo_orders ORDER BY reference",
                MAPPER
        );
    }

    public Optional<Cargo> findById(UUID id) {
        return jdbc.query(
                "SELECT * FROM cargo_orders WHERE id = ?",
                MAPPER, id
        ).stream().findFirst();
    }

    @org.springframework.transaction.annotation.Transactional
    public Optional<Cargo> updateStatus(UUID id, Cargo.Status status) {

        jdbc.queryForList(
                "SELECT id FROM cargo_orders WHERE id = ? FOR UPDATE",
                UUID.class, id);

        if (Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM dispatches
                    WHERE cargo_id = ?
                    AND status IN ('PLANNED', 'IN_TRANSIT')
                )
                """, Boolean.class, id))) {
            throw new com.wjlogistics.backend.shared.exception.ResourceReservedException();
        }
        return jdbc.query("""
                UPDATE cargo_orders
                SET status = ?,
                    updated_at = GREATEST(updated_at, clock_timestamp())
                WHERE id = ?
                  AND status <> 'DELIVERED'
                  AND (status <> 'CANCELLED' OR status = ?)
                RETURNING *
                """,
                MAPPER, status.name(), id, status.name()
        ).stream().findFirst();
    }
}
