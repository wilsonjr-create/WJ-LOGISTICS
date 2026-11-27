package com.wjlogistics.backend.identity.domain.security;

public enum RefreshTokenRevocationReason {

    LOGOUT,

    TOKEN_REUSE,

    PASSWORD_CHANGED,

    ACCOUNT_DISABLED,

    ADMINISTRATIVE_ACTION,

    SECURITY_EVENT
}
