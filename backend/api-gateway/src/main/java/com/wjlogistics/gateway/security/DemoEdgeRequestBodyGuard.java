package com.wjlogistics.gateway.security;

import org.reactivestreams.Publisher;
import org.springframework.http.server.reactive.ReactorHttpHandlerAdapter;
import reactor.core.publisher.Mono;
import reactor.netty.http.server.HttpServerRequest;
import reactor.netty.http.server.HttpServerResponse;

final class DemoEdgeRequestBodyGuard {

    private DemoEdgeRequestBodyGuard() {}

    static Publisher<Void> handle(
            HttpServerRequest request,
            HttpServerResponse response,
            ReactorHttpHandlerAdapter handler) {

        var headers = request.requestHeaders();

        if (headers.contains("Expect")) {
            return reject(response, 417,
                    "demo_expectation_not_supported");
        }

        if (headers.contains("Transfer-Encoding")) {
            return reject(response, 413,
                    "demo_request_body_not_allowed");
        }

        var lengths = headers.getAll("Content-Length");

        if (!lengths.isEmpty()
                && (lengths.size() != 1
                || !"0".equals(lengths.getFirst()))) {

            return reject(response, 413,
                    "demo_request_body_not_allowed");
        }

        return handler.apply(request, response);
    }

    private static Publisher<Void> reject(
            HttpServerResponse response,
            int status, String code) {

        String body = "{\"error\":\"" + code + "\"}";

        return response.status(status)
                .keepAlive(false)
                .header("Connection", "close")
                .header("Content-Type", "application/json")
                .header("Content-Length", Integer.toString(body.length()))
                .header("Cache-Control", "no-store")
                .header("Pragma", "no-cache")
                .header("X-Content-Type-Options", "nosniff")
                .sendString(Mono.just(body));
    }
}
