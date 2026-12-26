package com.itsupport.commandcenter.identity.application;

import com.itsupport.commandcenter.shared.error.Messages;

/**
 * Sign-in or token refresh refused (HTTP 401). The message is deliberately the same for an
 * unknown user, a wrong password, a locked or disabled account and an invalid refresh token, so
 * a response never tells which one it was. The reason is recorded in a {@link SecurityEvent}.
 */
public class AuthenticationFailedException extends RuntimeException {

    public static final String LOGIN_CODE = "auth.login.failed";
    public static final String REFRESH_CODE = "auth.session.expired";

    public AuthenticationFailedException(String code) {
        super(Messages.get(code), null, false, false);
    }
}
