package com.wjlogistics.backend.drivers;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class DriverRepository {

    private final JdbcTemplate jdbc;

    private static final RowMapper<Driver> MAPPER = (row, index) ->
            new Driver(
                    row.getObject("id", UUID.class),
                    row.getString("employee_code"),
                    row.getString("full_name"),
                    Driver.LicenseCategory.valueOf(row.getString("license_category")),
                    row.getObject("license_expires_on", LocalDate.class),
                    Driver.Status.valueOf(row.getString("status")),
                    row.getTimestamp("created_at").toInstant(),
                    row.getTimestamp("updated_at").toInstant()
            );

    public DriverRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Driver> create(
            String code,
            String name,
            Driver.LicenseCategory category,
            LocalDate expiresOn
    ) {
        return jdbc.query("""
                INSERT INTO drivers (
                    id, employee_code, full_name,
                    license_category, license_expires_on
                ) VALUES (?, ?, ?, ?, ?)
                ON CONFLICT (employee_code) DO NOTHING
                RETURNING *
                """,
                MAPPER,
                UUID.randomUUID(),
                code.toUpperCase(Locale.ROOT),
                name.strip(),
                category.name(),
                expiresOn
        ).stream().findFirst();
    }

    public List<Driver> findAll() {
        return jdbc.query(
                "SELECT * FROM drivers ORDER BY employee_code",
                MAPPER
        );
    }

    public Optional<Driver> findById(UUID id) {
        return jdbc.query(
                "SELECT * FROM drivers WHERE id = ?",
                MAPPER, id
        ).stream().findFirst();
    }

    @org.springframework.transaction.annotation.Transactional
    public Optional<Driver> updateStatus(UUID id, Driver.Status status) {

        jdbc.queryForList(
                "SELECT id FROM drivers WHERE id = ? FOR UPDATE",
                UUID.class, id);

        if (Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM dispatches
                    WHERE driver_id = ?
                    AND status IN ('PLANNED', 'IN_TRANSIT')
                )
                """, Boolean.class, id))) {
            throw new com.wjlogistics.backend.shared.exception.ResourceReservedException();
        }
        return jdbc.query("""
                UPDATE drivers
                SET status = ?, updated_at = CURRENT_TIMESTAMP
                WHERE id = ?
                RETURNING *
                """, MAPPER, status.name(), id
        ).stream().findFirst();
    }
}
