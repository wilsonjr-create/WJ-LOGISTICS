package com.wjlogistics.backend.identity.demo.application;

import com.wjlogistics.backend.identity.demo.domain.DemoSession;

import java.util.Objects;

/**
 * The raw credential is delivered only to the issuing caller.
 */
public record IssuedDemoSession(
        DemoSession session,
        String credential
) {

    public IssuedDemoSession {
        Objects.requireNonNull(session, "Session is required");
        Objects.requireNonNull(credential, "Credential is required");
    }

    @Override
    public String toString() {
        return "IssuedDemoSession[session=" + session
                + ", credential=REDACTED]";
    }
}
