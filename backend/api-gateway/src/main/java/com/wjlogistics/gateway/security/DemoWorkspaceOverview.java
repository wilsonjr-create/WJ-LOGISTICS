package com.wjlogistics.gateway.security;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;

record DemoWorkspaceOverview(String workspaceId, List<Delivery> deliveries) {

    private static final List<Route> ROUTES = List.of(
            new Route("Madrid", "Tarancón", "Valencia"),
            new Route("Barcelona", "Lleida", "Zaragoza"),
            new Route("Sevilla", "Écija", "Córdoba"),
            new Route("Bilbao", "Vitoria-Gasteiz", "Pamplona"),
            new Route("Valladolid", "Palencia", "Burgos"),
            new Route("Málaga", "Loja", "Granada"));

    private static final List<Status> STATUSES = List.of(
            Status.IN_TRANSIT, Status.IN_TRANSIT, Status.PLANNED, Status.DELIVERED);

    static DemoWorkspaceOverview forWorkspace(String workspaceId) {
        UUID workspace = UUID.fromString(workspaceId);
        String reference = "WJ-" + workspaceId.substring(0, 8).toUpperCase(Locale.ROOT);

        var deliveries = IntStream.range(0, STATUSES.size()).mapToObj(index -> {
            Route route = routeFor(workspace, index);
            UUID id = UUID.nameUUIDFromBytes((workspaceId + ":" + index).getBytes(StandardCharsets.UTF_8));
            return new Delivery(id.toString(), reference + "-0" + (index + 1),
                    route.origin(), route.destination(), STATUSES.get(index));
        }).toList();

        return new DemoWorkspaceOverview(workspaceId, deliveries);
    }

    Optional<DeliveryDetail> delivery(String id) {
        UUID workspace = UUID.fromString(workspaceId);
        return IntStream.range(0, deliveries.size())
                .filter(index -> deliveries.get(index).id().equals(id))
                .mapToObj(index -> new DeliveryDetail(workspaceId, deliveries.get(index), routeFor(workspace, index).stops()))
                .findFirst();
    }

    private static Route routeFor(UUID workspace, int index) {
        int start = Math.floorMod(workspace.hashCode(), ROUTES.size());
        return ROUTES.get((start + index) % ROUTES.size());
    }

    record Delivery(String id, String reference, String origin, String destination, Status status) {}

    record DeliveryDetail(String workspaceId, Delivery delivery, List<String> stops) {}

    enum Status { PLANNED, IN_TRANSIT, DELIVERED }

    private record Route(String origin, String waypoint, String destination) {
        List<String> stops() { return List.of(origin, waypoint, destination); }
    }
}
