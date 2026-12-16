package com.wjlogistics.gateway.security;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;

record DemoWorkspaceOverview(String workspaceId, List<Delivery> deliveries) {

    private static final List<Route> ROUTES = List.of(
            new Route(city("Madrid", 40.41650, -3.70256), city("Tarancón", 40.00851, -3.00731),
                    city("Valencia", 39.47391, -0.37966)),
            new Route(city("Madrid", 40.41650, -3.70256), city("Guadalajara", 40.63333, -3.16667),
                    city("Zaragoza", 41.65606, -0.87734)),
            new Route(city("Madrid", 40.41650, -3.70256), city("Bailén", 38.09639, -3.77786),
                    city("Córdoba", 37.89155, -4.77275)),
            new Route(city("Madrid", 40.41650, -3.70256), city("Soria", 41.76401, -2.46883),
                    city("Pamplona", 42.81687, -1.64323)),
            new Route(city("Madrid", 40.41650, -3.70256), city("Aranda de Duero", 41.67041, -3.68920),
                    city("Burgos", 42.34106, -3.70184)),
            new Route(city("Madrid", 40.41650, -3.70256), city("Jaén", 37.76922, -3.79028),
                    city("Granada", 37.18817, -3.60667)));

    private static final List<Status> STATUSES = List.of(
            Status.IN_TRANSIT, Status.IN_TRANSIT, Status.PLANNED, Status.DELIVERED);

    static DemoWorkspaceOverview forWorkspace(String workspaceId) {
        UUID workspace = UUID.fromString(workspaceId);
        String reference = "WJ-" + workspaceId.substring(0, 8).toUpperCase(Locale.ROOT);

        var deliveries = IntStream.range(0, STATUSES.size()).mapToObj(index -> {
            Route route = routeFor(workspace, index);
            UUID id = UUID.nameUUIDFromBytes((workspaceId + ":" + index).getBytes(StandardCharsets.UTF_8));
            return new Delivery(id.toString(), reference + "-0" + (index + 1),
                    route.origin().name(), route.destination().name(), STATUSES.get(index));
        }).toList();

        return new DemoWorkspaceOverview(workspaceId, deliveries);
    }

    Optional<DeliveryDetail> delivery(String id) {
        UUID workspace = UUID.fromString(workspaceId);
        return IntStream.range(0, deliveries.size())
                .filter(index -> deliveries.get(index).id().equals(id))
                .mapToObj(index -> {
                    Delivery delivery = deliveries.get(index);
                    Route route = routeFor(workspace, index);
                    double progress = switch (delivery.status()) {
                        case PLANNED -> 0;
                        case IN_TRANSIT -> index == 0 ? 0.36 : 0.68;
                        case DELIVERED -> 1;
                    };
                    return new DeliveryDetail(workspaceId, delivery, route.stops(), route.path(), progress);
                })
                .findFirst();
    }

    private static Route routeFor(UUID workspace, int index) {
        int start = Math.floorMod(workspace.hashCode(), ROUTES.size());
        return ROUTES.get((start + index) % ROUTES.size());
    }

    private static City city(String name, double latitude, double longitude) {
        return new City(name, new MapPoint(longitude, latitude));
    }

    record Delivery(String id, String reference, String origin, String destination, Status status) {}

    record DeliveryDetail(String workspaceId, Delivery delivery, List<String> stops, List<MapPoint> path, double progress) {}

    record MapPoint(double longitude, double latitude) {}

    enum Status { PLANNED, IN_TRANSIT, DELIVERED }

    private record City(String name, MapPoint point) {}

    private record Route(City origin, City waypoint, City destination) {
        List<String> stops() { return List.of(origin.name(), waypoint.name(), destination.name()); }
        List<MapPoint> path() { return List.of(origin.point(), waypoint.point(), destination.point()); }
    }
}
