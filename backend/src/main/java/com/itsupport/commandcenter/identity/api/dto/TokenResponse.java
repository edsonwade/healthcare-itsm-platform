package com.itsupport.commandcenter.identity.api.dto;

/**
 * Access token for the SPA, which keeps it in memory only (ADR-019). The refresh token is never
 * in a body: it travels only in the HttpOnly cookie.
 *
 * @param accessToken            signed JWT for the {@code Authorization: Bearer} header
 * @param tokenType              always {@code Bearer}
 * @param expiresIn              lifetime in seconds
 * @param passwordChangeRequired true until the forced password change is done
 */
public record TokenResponse(String accessToken, String tokenType, long expiresIn, boolean passwordChangeRequired) {

    @Override
    public String toString() {
        return "TokenResponse[tokenType=" + tokenType + ", expiresIn=" + expiresIn + ", passwordChangeRequired="
                + passwordChangeRequired + "]";
    }
}
