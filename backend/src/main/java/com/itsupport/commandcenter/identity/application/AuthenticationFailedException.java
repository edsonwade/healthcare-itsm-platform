package com.itsupport.commandcenter.identity.application;

/**
 * Sign-in or token refresh refused (HTTP 401). The message is deliberately the same for an
 * unknown user, a wrong password, a locked or disabled account and an invalid refresh token, so
 * a response never tells which one it was. The reason is recorded in a {@link SecurityEvent}.
 */
public class AuthenticationFailedException extends RuntimeException {

    public static final String LOGIN_DETAIL = "Invalid username or password.";
    public static final String REFRESH_DETAIL = "The session has expired. Sign in again.";

    public AuthenticationFailedException(String detail) {
        super(detail, null, false, false);
    }
}
