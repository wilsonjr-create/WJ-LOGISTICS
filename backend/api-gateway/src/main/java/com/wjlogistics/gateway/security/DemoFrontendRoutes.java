package com.wjlogistics.gateway.security;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.RouterFunctions;
import org.springframework.web.reactive.function.server.ServerResponse;

final class DemoFrontendRoutes {

    private static final Set<String> PAGES = Set.of(
            "/", "/demo", "/platform", "/solutions", "/technology", "/about");

    private DemoFrontendRoutes() {}

    static RouterFunction<ServerResponse> router(Path frontend) {
        var index = frontend.resolve("index.html");
        if (!Files.isRegularFile(index) || !Files.isReadable(index)
                || !Files.isDirectory(frontend.resolve("assets"))) {
            throw new IllegalArgumentException("Missing packaged demo frontend");
        }

        return RouterFunctions.route()
                .route(request -> (request.method() == HttpMethod.GET || request.method() == HttpMethod.HEAD)
                                && PAGES.contains(request.path().replaceFirst("(?<=.)/+$", "")),
                        request -> ServerResponse.ok()
                                .contentType(MediaType.TEXT_HTML)
                                .cacheControl(CacheControl.noStore())
                                .header("X-Content-Type-Options", "nosniff")
                                .bodyValue(new FileSystemResource(index)))
                .resources("/assets/**", directory(frontend.resolve("assets")))
                .resources("/brand/**", directory(frontend.resolve("brand")))
                .resource(request -> (request.method() == HttpMethod.GET || request.method() == HttpMethod.HEAD)
                                && request.path().equals("/favicon.svg"),
                        new FileSystemResource(frontend.resolve("favicon.svg")))
                .build();
    }

    private static FileSystemResource directory(Path path) {
        return new FileSystemResource(path.toString() + File.separator);
    }
}
