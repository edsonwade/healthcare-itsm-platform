package com.itsupport.commandcenter.identity.infrastructure;

import com.itsupport.commandcenter.identity.application.AccessTokenIssuer;
import com.itsupport.commandcenter.identity.application.AuthProperties;
import com.nimbusds.jose.jwk.ECKey;
import java.util.List;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

/**
 * Signs access tokens with ES256 (ADR-019). Header: {@code alg: ES256}, {@code typ: at+jwt}
 * (RFC 9068) and the {@code kid} of the signing key. Claims: {@code iss}, {@code aud}, {@code sub},
 * {@code jti}, {@code iat}, {@code nbf}, {@code exp}, {@code roles}, {@code tv} and
 * {@code pwd_change_required}; no personal data.
 */
@Component
public class JwtAccessTokenIssuer implements AccessTokenIssuer {

    /** JOSE {@code typ} header of access tokens (RFC 9068); the decoder requires it. */
    public static final String TOKEN_TYPE = "at+jwt";
    public static final String CLAIM_ROLES = "roles";
    public static final String CLAIM_TOKEN_VERSION = "tv";
    public static final String CLAIM_PWD_CHANGE_REQUIRED = "pwd_change_required";

    private final JwtEncoder encoder;
    private final String keyId;
    private final AuthProperties properties;

    public JwtAccessTokenIssuer(JwtEncoder encoder, ECKey jwtSigningKey, AuthProperties properties) {
        this.encoder = encoder;
        this.keyId = jwtSigningKey.getKeyID();
        this.properties = properties;
    }

    @Override
    public String issue(AccessTokenClaims claims) {
        JwsHeader header = JwsHeader.with(SignatureAlgorithm.ES256)
                .type(TOKEN_TYPE)
                .keyId(keyId)
                .build();
        JwtClaimsSet body = JwtClaimsSet.builder()
                .issuer(properties.jwt().issuer())
                .audience(List.of(properties.jwt().audience()))
                .subject(claims.subject().toString())
                .id(claims.jti())
                .issuedAt(claims.issuedAt())
                .notBefore(claims.issuedAt())
                .expiresAt(claims.expiresAt())
                .claim(CLAIM_ROLES, List.of(claims.role()))
                .claim(CLAIM_TOKEN_VERSION, claims.tokenVersion())
                .claim(CLAIM_PWD_CHANGE_REQUIRED, claims.passwordChangeRequired())
                .build();
        return encoder.encode(JwtEncoderParameters.from(header, body)).getTokenValue();
    }
}
