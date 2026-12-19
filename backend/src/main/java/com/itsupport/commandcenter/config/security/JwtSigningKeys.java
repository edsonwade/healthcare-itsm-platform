package com.itsupport.commandcenter.config.security;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.Curve;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.KeyUse;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPublicKeySpec;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.Base64;
import java.util.stream.Collectors;
import org.bouncycastle.jce.ECNamedCurveTable;
import org.bouncycastle.jce.spec.ECNamedCurveParameterSpec;

/**
 * Loads the ES256 signing key (ADR-019). The key is a P-256 private key in a PKCS#8 PEM file whose
 * path comes from {@code APP_SECURITY_JWT_PRIVATE_KEY_FILE} (env var or Docker secret); it is never
 * in the repository, configuration or database. The public key is derived from it, and the
 * {@code kid} is the RFC 7638 thumbprint of the public key, so rotating the file rotates the kid.
 *
 * <p>Generate one with {@code openssl genpkey -algorithm EC -pkeyopt ec_paramgen_curve:P-256}.
 * Error messages name the file but never include its content.
 */
public final class JwtSigningKeys {

    private static final String CURVE_NAME = "secp256r1";

    private JwtSigningKeys() {
    }

    /** Reads and checks the key file; fails with a message that never contains key material. */
    public static ECKey load(Path file) {
        String pem;
        try {
            pem = Files.readString(file, StandardCharsets.US_ASCII);
        } catch (IOException | SecurityException unreadable) {
            throw new IllegalStateException("JWT signing key file cannot be read: " + file);
        }
        ECPrivateKey privateKey;
        try {
            String base64 = pem.lines()
                    .map(String::strip)
                    .filter(line -> !line.isEmpty() && !line.startsWith("-----"))
                    .collect(Collectors.joining());
            byte[] der = Base64.getDecoder().decode(base64);
            privateKey = (ECPrivateKey) KeyFactory.getInstance("EC").generatePrivate(new PKCS8EncodedKeySpec(der));
        } catch (IllegalArgumentException | GeneralSecurityException | ClassCastException invalid) {
            throw new IllegalStateException("JWT signing key file is not a PKCS#8 PEM EC private key: " + file);
        }
        return toJwk(privateKey, derivePublicKey(privateKey, file));
    }

    /** A throw-away key for the {@code local} profile only; tokens stop working after a restart. */
    public static ECKey generateEphemeral() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
            generator.initialize(new ECGenParameterSpec(CURVE_NAME));
            KeyPair pair = generator.generateKeyPair();
            return toJwk((ECPrivateKey) pair.getPrivate(), (ECPublicKey) pair.getPublic());
        } catch (GeneralSecurityException unavailable) {
            throw new IllegalStateException("Cannot generate a P-256 key pair", unavailable);
        }
    }

    private static ECPublicKey derivePublicKey(ECPrivateKey privateKey, Path file) {
        ECNamedCurveParameterSpec p256 = ECNamedCurveTable.getParameterSpec(CURVE_NAME);
        BigInteger order = privateKey.getParams().getOrder();
        if (!p256.getN().equals(order) || privateKey.getParams().getCurve().getField().getFieldSize() != 256) {
            throw new IllegalStateException("JWT signing key must be on curve P-256 (ES256): " + file);
        }
        org.bouncycastle.math.ec.ECPoint q = p256.getG().multiply(privateKey.getS()).normalize();
        ECPoint w = new ECPoint(q.getAffineXCoord().toBigInteger(), q.getAffineYCoord().toBigInteger());
        try {
            return (ECPublicKey) KeyFactory.getInstance("EC")
                    .generatePublic(new ECPublicKeySpec(w, privateKey.getParams()));
        } catch (GeneralSecurityException invalid) {
            throw new IllegalStateException("JWT signing key file holds an invalid EC key: " + file);
        }
    }

    private static ECKey toJwk(ECPrivateKey privateKey, ECPublicKey publicKey) {
        try {
            String kid = new ECKey.Builder(Curve.P_256, publicKey).build().computeThumbprint().toString();
            return new ECKey.Builder(Curve.P_256, publicKey)
                    .privateKey(privateKey)
                    .keyUse(KeyUse.SIGNATURE)
                    .algorithm(JWSAlgorithm.ES256)
                    .keyID(kid)
                    .build();
        } catch (JOSEException invalid) {
            throw new IllegalStateException("Cannot build the JWT signing key", invalid);
        }
    }
}
