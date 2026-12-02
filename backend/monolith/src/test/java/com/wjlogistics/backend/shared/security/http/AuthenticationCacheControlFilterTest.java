package com.wjlogistics.backend.shared.security.http;

import jakarta.servlet.ServletException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.*;

class AuthenticationCacheControlFilterTest {

    private AuthenticationCacheControlFilter filter;

    @BeforeEach
    void setUp() {
        filter = new AuthenticationCacheControlFilter();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/api/v1/auth",
            "/api/v1/auth/",
            "/api/v1/auth/login",
            "/api/v1/auth/refresh",
            "/api/v1/auth/logout"
    })
    void shouldProtectAuthenticationRoutes(String path)
            throws Exception {

        MockHttpServletRequest request =
                new MockHttpServletRequest("POST", path);

        MockHttpServletResponse response =
                new MockHttpServletResponse();

        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertCacheProtection(response);

        assertSame(request, chain.getRequest());
        assertSame(response, chain.getResponse());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/api/v1/vehicles",
            "/api/v1/authentication",
            "/api/v1/auth-extra",
            "/actuator/health"
    })
    void shouldNotModifyUnrelatedRoutes(String path)
            throws Exception {

        MockHttpServletRequest request =
                new MockHttpServletRequest("GET", path);

        MockHttpServletResponse response =
                new MockHttpServletResponse();

        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertNull(response.getHeader(
                HttpHeaders.CACHE_CONTROL
        ));

        assertNull(response.getHeader(
                HttpHeaders.PRAGMA
        ));

        assertNull(response.getHeader(
                HttpHeaders.EXPIRES
        ));

        assertSame(request, chain.getRequest());
        assertSame(response, chain.getResponse());
    }

    @Test
    void shouldSupportApplicationContextPath()
            throws Exception {

        MockHttpServletRequest request =
                new MockHttpServletRequest(
                        "POST",
                        "/wjlogistics/api/v1/auth/login"
                );

        request.setContextPath("/wjlogistics");

        MockHttpServletResponse response =
                new MockHttpServletResponse();

        filter.doFilter(
                request,
                response,
                new MockFilterChain()
        );

        assertCacheProtection(response);
    }

    @Test
    void shouldSetHeadersBeforeInvokingFilterChain()
            throws Exception {

        MockHttpServletRequest request =
                new MockHttpServletRequest(
                        "POST",
                        "/api/v1/auth/login"
                );

        MockHttpServletResponse response =
                new MockHttpServletResponse();

        filter.doFilter(
                request,
                response,
                (servletRequest, servletResponse) -> {

                    assertSame(request, servletRequest);
                    assertSame(response, servletResponse);

                    assertCacheProtection(response);

                    response.setStatus(401);
                }
        );

        assertEquals(401, response.getStatus());

        assertCacheProtection(response);
    }

    @Test
    void shouldPropagateFilterChainException() {

        MockHttpServletRequest request =
                new MockHttpServletRequest(
                        "POST",
                        "/api/v1/auth/login"
                );

        MockHttpServletResponse response =
                new MockHttpServletResponse();

        ServletException failure =
                new ServletException("Test failure");

        ServletException actual = assertThrows(
                ServletException.class,
                () -> filter.doFilter(
                        request,
                        response,
                        (servletRequest, servletResponse) -> {
                            throw failure;
                        }
                )
        );

        assertSame(failure, actual);

        assertCacheProtection(response);
    }

    private static void assertCacheProtection(
            MockHttpServletResponse response
    ) {

        assertEquals(
                "no-store",
                response.getHeader(HttpHeaders.CACHE_CONTROL)
        );

        assertEquals(
                "no-cache",
                response.getHeader(HttpHeaders.PRAGMA)
        );

        assertEquals(
                0L,
                response.getDateHeader(HttpHeaders.EXPIRES)
        );
    }
}
