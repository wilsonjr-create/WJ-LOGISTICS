package com.wjlogistics.health;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

public final class ContainerHealthProbe {

    private static final int TIMEOUT_MS = 3000;
    private static final int MAX_BODY_BYTES = 8192;

    private static final String UP_STATUS =
        "\"status\"\\s*:\\s*\"UP\"";

    private static final String HEALTH_GROUPS =
        "\"groups\"\\s*:\\s*\\[\\s*" +
        "(?:\"[A-Za-z0-9_-]+\"\\s*" +
        "(?:,\\s*\"[A-Za-z0-9_-]+\"\\s*)*)?" +
        "\\]";

    private static final Pattern UP_RESPONSE = Pattern.compile(
        "\\s*\\{\\s*(?:" +
        UP_STATUS + "(?:\\s*,\\s*" + HEALTH_GROUPS + ")?" +
        "|" + HEALTH_GROUPS + "\\s*,\\s*" + UP_STATUS +
        ")\\s*\\}\\s*"
    );

    private ContainerHealthProbe() {
    }

    static boolean isHealthy(URI endpoint) {
        HttpURLConnection connection = null;

        try {
            if (!"http".equals(endpoint.getScheme())
                    || endpoint.getHost() == null) {
                return false;
            }

            connection = (HttpURLConnection)
                    endpoint.toURL().openConnection(Proxy.NO_PROXY);

            connection.setRequestMethod("GET");
            connection.setConnectTimeout(TIMEOUT_MS);
            connection.setReadTimeout(TIMEOUT_MS);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("Accept", "application/json");

            if (connection.getResponseCode() != 200) {
                return false;
            }

            try (var input = connection.getInputStream()) {
                byte[] bytes = input.readNBytes(MAX_BODY_BYTES + 1);

                if (bytes.length > MAX_BODY_BYTES) {
                    return false;
                }

                String body = new String(
                    bytes, StandardCharsets.UTF_8
                );

                return UP_RESPONSE.matcher(body).matches();
            }
        } catch (IOException | IllegalArgumentException exception) {
            return false;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    public static void main(String[] args) {
        if (args.length != 2) {
            System.err.println("Invalid health probe arguments");
            System.exit(2);
        }

        try {
            for (String argument : args) {
                if (!isHealthy(URI.create(argument))) {
                    System.err.println("UNHEALTHY");
                    System.exit(1);
                }
            }

            System.out.println("HEALTHY");
        } catch (IllegalArgumentException exception) {
            System.err.println("Invalid health probe endpoint");
            System.exit(2);
        }
    }
}
