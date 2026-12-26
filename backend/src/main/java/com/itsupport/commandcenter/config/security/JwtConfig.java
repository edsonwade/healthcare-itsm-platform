package com.itsupport.commandcenter.config.security;

import com.itsupport.commandcenter.identity.application.AccessTokenValidationService;
import com.itsupport.commandcenter.identity.application.AuthProperties;
import com.itsupport.commandcenter.identity.infrastructure.JwtAccessTokenIssuer;
import com.itsupport.commandcenter.shared.error.InvalidStateException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.proc.DefaultJOSEObjectTypeVerifier;
import com.nimbusds.jose.proc.JWSVerificationKeySelector;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jwt.proc.DefaultJWTProcessor;
import java.nio.file.Path;
import java.time.Clock;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/**
 * ES256 encoder and decoder for access tokens (ADR-019).
 *
 * <p>The decoder is pinned: it accepts only ES256 signatures made with the configured key and
 * header {@code typ: at+jwt}, so {@code alg: none}, HS256 (key confusion) and foreign keys fail
 * before any claim is read. It then requires {@code iss}, {@code aud}, {@code sub}, {@code jti},
 * {@code exp}, {@code tv} and {@code roles}, checks {@code exp}/{@code nbf} against the application
 * clock with at most 30 s skew, and finally asks the identity module whether the token was revoked
 * (token version, {@code jti} deny-list, user enabled and not locked).
 */
@Configuration(proxyBeanMethods = false)
public class JwtConfig {

    private static final Logger LOG = LoggerFactory.getLogger(JwtConfig.class);

    @Bean
    ECKey jwtSigningKey(AuthProperties properties) {
        String file = properties.jwt().privateKeyFile();
        if (file != null) {
            return JwtSigningKeys.load(Path.of(file));
        }
        if (properties.jwt().ephemeralKeyAllowed()) {
            LOG.warn("APP_SECURITY_JWT_PRIVATE_KEY_FILE is not set: using a throw-away signing key "
                    + "(local profile only; tokens stop working after a restart)");
            return JwtSigningKeys.generateEphemeral();
        }
        throw new InvalidStateException("jwt.key.path-missing");
    }

    @Bean
    JwtEncoder jwtEncoder(ECKey jwtSigningKey) {
        return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(jwtSigningKey)));
    }

    @Bean
    JwtDecoder jwtDecoder(ECKey jwtSigningKey, AuthProperties properties, Clock clock,
            AccessTokenValidationService revocation) {
        DefaultJWTProcessor<SecurityContext> processor = new DefaultJWTProcessor<>();
        processor.setJWSKeySelector(new JWSVerificationKeySelector<>(JWSAlgorithm.ES256,
                new ImmutableJWKSet<>(new JWKSet(jwtSigningKey.toPublicJWK()))));
        processor.setJWSTypeVerifier(
                new DefaultJOSEObjectTypeVerifier<>(new JOSEObjectType(JwtAccessTokenIssuer.TOKEN_TYPE)));
        // Time and claims are checked below by Spring's validators with the application clock.
        processor.setJWTClaimsSetVerifier((claims, context) -> {
        });
        NimbusJwtDecoder decoder = new NimbusJwtDecoder(processor);

        JwtTimestampValidator timestamps = new JwtTimestampValidator(properties.jwt().clockSkew());
        timestamps.setClock(clock);
        String audience = properties.jwt().audience();
        List<OAuth2TokenValidator<Jwt>> validators = List.of(
                required(JwtClaimNames.EXP), required(JwtClaimNames.SUB), required(JwtClaimNames.JTI),
                required(JwtAccessTokenIssuer.CLAIM_TOKEN_VERSION), required(JwtAccessTokenIssuer.CLAIM_ROLES),
                timestamps,
                new JwtIssuerValidator(properties.jwt().issuer()),
                new JwtClaimValidator<Collection<String>>(JwtClaimNames.AUD,
                        aud -> aud != null && aud.contains(audience)));
        OAuth2TokenValidator<Jwt> standard = new DelegatingOAuth2TokenValidator<>(validators);
        OAuth2TokenValidator<Jwt> notRevoked = revocationValidator(revocation);
        decoder.setJwtValidator(jwt -> {
            OAuth2TokenValidatorResult result = standard.validate(jwt);
            return result.hasErrors() ? result : notRevoked.validate(jwt);
        });
        return decoder;
    }

    private static OAuth2TokenValidator<Jwt> required(String claim) {
        return new JwtClaimValidator<Object>(claim, value -> value != null);
    }

    /** Server-side revocation: runs only when every other check passed. */
    private static OAuth2TokenValidator<Jwt> revocationValidator(AccessTokenValidationService revocation) {
        OAuth2Error revoked = new OAuth2Error(OAuth2ErrorCodes.INVALID_TOKEN, "The token is no longer valid", null);
        return jwt -> {
            try {
                UUID userId = UUID.fromString(jwt.getSubject());
                Object version = jwt.getClaim(JwtAccessTokenIssuer.CLAIM_TOKEN_VERSION);
                if (!(version instanceof Number number)) {
                    return OAuth2TokenValidatorResult.failure(revoked);
                }
                return revocation.isStillValid(userId, number.longValue(), jwt.getId())
                        ? OAuth2TokenValidatorResult.success()
                        : OAuth2TokenValidatorResult.failure(revoked);
            } catch (IllegalArgumentException | NullPointerException malformed) {
                return OAuth2TokenValidatorResult.failure(revoked);
            }
        };
    }
}
