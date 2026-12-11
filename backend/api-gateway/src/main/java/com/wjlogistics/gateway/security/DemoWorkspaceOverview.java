package com.wjlogistics.gateway.security;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.IntStream;

record DemoWorkspaceOverview(String workspaceId, List<Delivery> deliveries) {

    private static final List<Route> ROUTES = List.of(
            new Route("Madrid", "Valencia"),
            new Route("Barcelona", "Zaragoza"),
            new Route("Sevilla", "Córdoba"),
            new Route("Bilbao", "Pamplona"),
            new Route("Valladolid", "Burgos"),
            new Route("Málaga", "Granada"));

    private static final List<Status> STATUSES = List.of(
            Status.IN_TRANSIT, Status.IN_TRANSIT, Status.PLANNED, Status.DELIVERED);

    static DemoWorkspaceOverview forWorkspace(String workspaceId) {
        int firstRoute = Math.floorMod(UUID.fromString(workspaceId).hashCode(), ROUTES.size());
        String reference = "WJ-" + workspaceId.substring(0, 8).toUpperCase(Locale.ROOT);

        var deliveries = IntStream.range(0, STATUSES.size()).mapToObj(index -> {
            Route route = ROUTES.get((firstRoute + index) % ROUTES.size());
            return new Delivery(reference + "-0" + (index + 1),
                    route.origin(), route.destination(), STATUSES.get(index));
        }).toList();

        return new DemoWorkspaceOverview(workspaceId, deliveries);
    }

    record Delivery(String reference, String origin, String destination, Status status) {}

    enum Status { PLANNED, IN_TRANSIT, DELIVERED }

    private record Route(String origin, String destination) {}
}
