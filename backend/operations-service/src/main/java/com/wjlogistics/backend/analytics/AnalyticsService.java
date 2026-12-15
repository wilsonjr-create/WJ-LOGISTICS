package com.wjlogistics.backend.analytics;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.stereotype.Service;

@Service
public class AnalyticsService {

    private final JdbcTemplate jdbc;

    public AnalyticsService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static final String SQL = """
            WITH clock AS (
                SELECT statement_timestamp() AS as_of
            ),
            bounds AS (
                SELECT as_of,
                    (as_of AT TIME ZONE 'Europe/Madrid')::date AS to_date,
                    (as_of AT TIME ZONE 'Europe/Madrid')::date - 29 AS from_date
                FROM clock
            ),
            active_dispatches AS (
                SELECT vehicle_id, driver_id
                FROM dispatches
                WHERE status IN ('PLANNED', 'IN_TRANSIT')
            ),
            fleet AS (
                SELECT
                    COUNT(*) AS total_vehicles,
                    COUNT(*) FILTER (
                        WHERE v.status <> 'INACTIVE'
                    ) AS non_inactive_vehicles,
                    COUNT(*) FILTER (
                        WHERE v.status = 'AVAILABLE'
                        AND a.vehicle_id IS NULL
                    ) AS available_vehicles,
                    COUNT(*) FILTER (
                        WHERE v.status <> 'INACTIVE'
                        AND (
                            a.vehicle_id IS NOT NULL
                            OR v.status = 'IN_TRANSIT'
                        )
                    ) AS allocated_vehicles
                FROM vehicles v
                LEFT JOIN active_dispatches a ON a.vehicle_id = v.id
            ),
            driver_summary AS (
                SELECT
                    COUNT(*) AS total_drivers,
                    COUNT(*) FILTER (
                        WHERE d.status = 'AVAILABLE'
                        AND d.license_expires_on >= b.to_date
                        AND a.driver_id IS NULL
                    ) AS available_drivers,
                    COUNT(*) FILTER (
                        WHERE a.driver_id IS NOT NULL
                    ) AS reserved_drivers
                FROM drivers d
                CROSS JOIN bounds b
                LEFT JOIN active_dispatches a ON a.driver_id = d.id
            ),
            dispatch_summary AS (
                SELECT
                    COUNT(*) FILTER (
                        WHERE status = 'PLANNED'
                    ) AS planned,
                    COUNT(*) FILTER (
                        WHERE status = 'IN_TRANSIT'
                    ) AS in_transit,
                    COUNT(*) FILTER (
                        WHERE status = 'COMPLETED'
                    ) AS completed_all,
                    COUNT(*) FILTER (
                        WHERE status = 'CANCELLED'
                    ) AS cancelled
                FROM dispatches
            ),
            period_deliveries AS (
                SELECT
                    (d.ended_at AT TIME ZONE 'Europe/Madrid')::date
                        AS delivery_date,
                    c.weight_kg,
                    EXTRACT(EPOCH FROM (d.ended_at - d.started_at))
                        AS duration_seconds
                FROM dispatches d
                JOIN cargo_orders c ON c.id = d.cargo_id
                CROSS JOIN bounds b
                WHERE d.status = 'COMPLETED'
                AND d.ended_at >= (
                    b.from_date::timestamp AT TIME ZONE 'Europe/Madrid'
                )
                AND d.ended_at <= b.as_of
            ),
            delivery_summary AS (
                SELECT
                    COUNT(*) AS completed_period,
                    COALESCE(SUM(weight_kg), 0) AS delivered_kg,
                    ROUND(AVG(duration_seconds), 2) AS average_seconds
                FROM period_deliveries
            ),
            daily_summary AS (
                SELECT
                    delivery_date,
                    COUNT(*) AS completed_daily,
                    SUM(weight_kg) AS weight_daily
                FROM period_deliveries
                GROUP BY delivery_date
            )
            SELECT
                b.as_of,
                b.from_date,
                b.to_date,
                f.*,
                dr.*,
                ds.*,
                dl.*,
                b.from_date + day_offset.n AS report_date,
                COALESCE(day.completed_daily, 0) AS completed_daily,
                COALESCE(day.weight_daily, 0) AS weight_daily
            FROM bounds b
            CROSS JOIN fleet f
            CROSS JOIN driver_summary dr
            CROSS JOIN dispatch_summary ds
            CROSS JOIN delivery_summary dl
            CROSS JOIN generate_series(0, 29) AS day_offset(n)
            LEFT JOIN daily_summary day
                ON day.delivery_date = b.from_date + day_offset.n
            ORDER BY report_date
            """;

    public OperationalAnalytics snapshot() {

        return jdbc.query(SQL,
                (ResultSetExtractor<OperationalAnalytics>) rows -> {

            if (!rows.next()) {
                throw new IllegalStateException("Missing analytics snapshot.");
            }

            var generatedAt = rows.getTimestamp("as_of").toInstant();

            var fromDate = rows.getObject("from_date", LocalDate.class);
            var toDate = rows.getObject("to_date", LocalDate.class);

            long nonInactive = rows.getLong("non_inactive_vehicles");
            long allocated = rows.getLong("allocated_vehicles");

            BigDecimal utilization = nonInactive == 0
                    ? BigDecimal.ZERO
                    : BigDecimal.valueOf(allocated)
                        .multiply(BigDecimal.valueOf(100))
                        .divide(
                            BigDecimal.valueOf(nonInactive),
                            2,
                            RoundingMode.HALF_UP
                        );

            var fleet = new OperationalAnalytics.Fleet(
                    rows.getLong("total_vehicles"),
                    nonInactive,
                    rows.getLong("available_vehicles"),
                    allocated,
                    utilization
            );

            var drivers = new OperationalAnalytics.Drivers(
                    rows.getLong("total_drivers"),
                    rows.getLong("available_drivers"),
                    rows.getLong("reserved_drivers")
            );

            var dispatches = new OperationalAnalytics.Dispatches(
                    rows.getLong("planned"),
                    rows.getLong("in_transit"),
                    rows.getLong("completed_all"),
                    rows.getLong("cancelled")
            );

            var deliveries = new OperationalAnalytics.Deliveries(
                    rows.getLong("completed_period"),
                    rows.getBigDecimal("delivered_kg"),
                    rows.getBigDecimal("average_seconds")
            );

            var daily = new ArrayList<OperationalAnalytics.DailyDelivery>();

            do {
                daily.add(new OperationalAnalytics.DailyDelivery(
                        rows.getObject("report_date", LocalDate.class),
                        rows.getLong("completed_daily"),
                        rows.getBigDecimal("weight_daily")
                ));
            } while (rows.next());

            return new OperationalAnalytics(
                    generatedAt,
                    "Europe/Madrid",
                    fromDate,
                    toDate,
                    fleet,
                    drivers,
                    dispatches,
                    deliveries,
                    List.copyOf(daily)
            );
        });
    }
}
