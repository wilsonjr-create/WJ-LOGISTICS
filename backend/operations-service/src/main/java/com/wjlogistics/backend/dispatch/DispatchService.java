package com.wjlogistics.backend.dispatch;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class DispatchService {

    private final JdbcTemplate jdbc;

    private static final ZoneId BUSINESS_ZONE =
            ZoneId.of("Europe/Madrid");

    private record CargoInfo(
            UUID customerId, String status, BigDecimal weight
    ) {}

    private record VehicleInfo(
            String status, String type, BigDecimal capacity, long mileage
    ) {}

    private record DriverInfo(
            String status, String category, LocalDate expiresOn
    ) {}

    private record Resources(
            CargoInfo cargo,
            String customerStatus,
            VehicleInfo vehicle,
            DriverInfo driver
    ) {}

    public DispatchService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static Instant instant(ResultSet row, String column)
            throws SQLException {
        var value = row.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    private static final RowMapper<Dispatch> MAPPER = (row, index) ->
            new Dispatch(
                    row.getObject("id", UUID.class),
                    row.getString("reference"),
                    row.getObject("cargo_id", UUID.class),
                    row.getObject("vehicle_id", UUID.class),
                    row.getObject("driver_id", UUID.class),
                    Dispatch.Status.valueOf(row.getString("status")),
                    instant(row, "created_at"),
                    instant(row, "started_at"),
                    instant(row, "ended_at")
            );

    private static ResponseStatusException conflict(String reason) {
        return new ResponseStatusException(HttpStatus.CONFLICT, reason);
    }

    private <T> T require(
            String sql, RowMapper<T> mapper, UUID id
    ) {
        return jdbc.query(sql, mapper, id).stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Operational resource not found."));
    }

    public List<Dispatch> findAll() {
        return jdbc.query(
                "SELECT * FROM dispatches ORDER BY created_at DESC, reference",
                MAPPER
        );
    }

    public Dispatch findById(UUID id) {
        return require(
                "SELECT * FROM dispatches WHERE id = ?",
                MAPPER, id
        );
    }

    private Dispatch lockDispatch(UUID id) {
        return require(
                "SELECT * FROM dispatches WHERE id = ? FOR UPDATE",
                MAPPER, id
        );
    }

    private Resources lockResources(
            UUID cargoId, UUID vehicleId, UUID driverId
    ) {
        var cargo = require("""
                SELECT customer_id, status, weight_kg
                FROM cargo_orders WHERE id = ? FOR UPDATE
                """, (row, index) -> new CargoInfo(
                row.getObject("customer_id", UUID.class),
                row.getString("status"),
                row.getBigDecimal("weight_kg")
        ), cargoId);

        String customer = require("""
                SELECT status FROM customers
                WHERE id = ? FOR SHARE
                """, (row, index) -> row.getString("status"),
                cargo.customerId());

        var vehicle = require("""
                SELECT status, type, load_capacity_kg, mileage
                FROM vehicles WHERE id = ? FOR UPDATE
                """, (row, index) -> new VehicleInfo(
                row.getString("status"),
                row.getString("type"),
                row.getBigDecimal("load_capacity_kg"),
                row.getLong("mileage")
        ), vehicleId);

        var driver = require("""
                SELECT status, license_category, license_expires_on
                FROM drivers WHERE id = ? FOR UPDATE
                """, (row, index) -> new DriverInfo(
                row.getString("status"),
                row.getString("license_category"),
                row.getObject("license_expires_on", LocalDate.class)
        ), driverId);

        return new Resources(cargo, customer, vehicle, driver);
    }

    private void verifyEligibility(Resources resources) {

        if (!resources.customerStatus().equals("ACTIVE")) {
            throw conflict("Customer is inactive.");
        }

        if (!resources.cargo().status().equals("READY")) {
            throw conflict("Cargo is not ready.");
        }

        if (!resources.vehicle().status().equals("AVAILABLE")
                || !resources.driver().status().equals("AVAILABLE")) {
            throw conflict("Vehicle or driver is unavailable.");
        }

        if (resources.vehicle().capacity()
                .compareTo(resources.cargo().weight()) < 0) {
            throw conflict("Vehicle capacity exceeded.");
        }

        if (resources.driver().expiresOn()
                .isBefore(LocalDate.now(BUSINESS_ZONE))) {
            throw conflict("Driver license has expired.");
        }

        // Conservative pilot scope: TRUCK with category CE.
        if (!resources.vehicle().type().equals("TRUCK")
                || !resources.driver().category().equals("CE")) {
            throw conflict("Vehicle and license combination unsupported.");
        }
    }

    @Transactional
    public Dispatch plan(DispatchRegistration request) {

        var resources = lockResources(
                request.cargoId(), request.vehicleId(), request.driverId());

        verifyEligibility(resources);

        return jdbc.query("""
                INSERT INTO dispatches (
                    id, reference, cargo_id, vehicle_id, driver_id
                ) VALUES (?, ?, ?, ?, ?)
                ON CONFLICT DO NOTHING
                RETURNING *
                """,
                MAPPER,
                UUID.randomUUID(),
                request.reference().toUpperCase(Locale.ROOT),
                request.cargoId(),
                request.vehicleId(),
                request.driverId()
        ).stream().findFirst().orElseThrow(
                () -> conflict("Reference or resource already assigned."));
    }

    private void requireState(Dispatch dispatch, Dispatch.Status expected) {
        if (dispatch.status() != expected) {
            throw conflict("Invalid dispatch transition.");
        }
    }

    @Transactional
    public Dispatch start(UUID id) {

        Dispatch dispatch = lockDispatch(id);
        requireState(dispatch, Dispatch.Status.PLANNED);

        verifyEligibility(lockResources(
                dispatch.cargoId(), dispatch.vehicleId(), dispatch.driverId()));

        jdbc.update("""
                UPDATE vehicles
                SET status = 'IN_TRANSIT',
                    updated_at = GREATEST(updated_at, clock_timestamp())
                WHERE id = ?
                """, dispatch.vehicleId());

        jdbc.update("""
                UPDATE drivers
                SET status = 'UNAVAILABLE',
                    updated_at = GREATEST(updated_at, clock_timestamp())
                WHERE id = ?
                """, dispatch.driverId());

        return require("""
                UPDATE dispatches
                SET status = 'IN_TRANSIT',
                    started_at = GREATEST(created_at, clock_timestamp())
                WHERE id = ?
                RETURNING *
                """, MAPPER, id);
    }

    @Transactional
    public Dispatch complete(UUID id, long mileage) {

        Dispatch dispatch = lockDispatch(id);
        requireState(dispatch, Dispatch.Status.IN_TRANSIT);

        var resources = lockResources(
                dispatch.cargoId(), dispatch.vehicleId(), dispatch.driverId());

        if (mileage < resources.vehicle().mileage()) {
            throw conflict("Mileage cannot decrease.");
        }

        if (!resources.vehicle().status().equals("IN_TRANSIT")
                || !resources.driver().status().equals("UNAVAILABLE")
                || !resources.cargo().status().equals("READY")) {
            throw conflict("Dispatch resource state is inconsistent.");
        }

        jdbc.update("""
                UPDATE vehicles
                SET status = 'AVAILABLE', mileage = ?,
                    updated_at = GREATEST(updated_at, clock_timestamp())
                WHERE id = ?
                """, mileage, dispatch.vehicleId());

        jdbc.update("""
                UPDATE drivers
                SET status = 'AVAILABLE',
                    updated_at = GREATEST(updated_at, clock_timestamp())
                WHERE id = ?
                """, dispatch.driverId());

        jdbc.update("""
                UPDATE cargo_orders
                SET status = 'DELIVERED',
                    updated_at = GREATEST(updated_at, clock_timestamp())
                WHERE id = ?
                """, dispatch.cargoId());

        return require("""
                UPDATE dispatches
                SET status = 'COMPLETED',
                    ended_at = GREATEST(started_at, clock_timestamp())
                WHERE id = ?
                RETURNING *
                """, MAPPER, id);
    }

    @Transactional
    public Dispatch cancel(UUID id) {

        Dispatch dispatch = lockDispatch(id);
        requireState(dispatch, Dispatch.Status.PLANNED);

        lockResources(
                dispatch.cargoId(), dispatch.vehicleId(), dispatch.driverId());

        return require("""
                UPDATE dispatches
                SET status = 'CANCELLED',
                    ended_at = GREATEST(created_at, clock_timestamp())
                WHERE id = ?
                RETURNING *
                """, MAPPER, id);
    }
}
