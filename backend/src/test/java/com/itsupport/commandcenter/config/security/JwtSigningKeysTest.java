package com.itsupport.commandcenter.config.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.itsupport.commandcenter.identity.application.AuthProperties;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.Curve;
import com.nimbusds.jose.jwk.ECKey;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.time.Duration;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * AC-7: the signing key comes only from the file named by {@code APP_SECURITY_JWT_PRIVATE_KEY_FILE};
 * tests generate their keys at runtime. Key files are written with the PKCS#8 body only: the loader
 * skips the PEM armour lines, so the content is the same as an {@code openssl genpkey} file.
 */
class JwtSigningKeysTest {

    @TempDir
    Path dir;

    @Test
    void loadsAGeneratedP256KeyFileDerivesThePublicKeyAndUsesTheThumbprintAsKid() throws Exception {
        KeyPair pair = generate("secp256r1");
        Path file = writeKeyFile(pair);

        ECKey key = JwtSigningKeys.load(file);

        assertThat(key.getCurve()).isEqualTo(Curve.P_256);
        assertThat(key.getAlgorithm()).isEqualTo(JWSAlgorithm.ES256);
        assertThat(key.isPrivate()).isTrue();
        assertThat(key.toECPrivateKey().getS()).isEqualTo(((java.security.interfaces.ECPrivateKey) pair.getPrivate()).getS());
        assertThat(key.toECPublicKey().getW()).isEqualTo(((ECPublicKey) pair.getPublic()).getW());
        assertThat(key.getKeyID()).isEqualTo(key.toPublicJWK().computeThumbprint().toString());
        assertThat(key.toPublicJWK().isPrivate()).isFalse();
    }

    @Test
    void refusesAMissingFileWithoutLeakingAnything() {
        Path missing = dir.resolve("missing.pem");
        assertThatThrownBy(() -> JwtSigningKeys.load(missing))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("cannot be read");
    }

    @Test
    void refusesAFileThatIsNotAnEcPrivateKeyAndNeverEchoesItsContent() throws Exception {
        String content = Base64.getEncoder().encodeToString("not a key at all, just some bytes".getBytes());
        Path file = Files.writeString(dir.resolve("garbage.pem"), content, StandardCharsets.US_ASCII);
        assertThatThrownBy(() -> JwtSigningKeys.load(file))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("not a PKCS#8 PEM EC private key")
                .message().doesNotContain(content);
    }

    @Test
    void refusesAKeyOnAnotherCurve() throws Exception {
        Path file = writeKeyFile(generate("secp384r1"));
        assertThatThrownBy(() -> JwtSigningKeys.load(file))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("P-256");
    }

    @Test
    void ephemeralKeysAreFreshP256Keys() {
        ECKey first = JwtSigningKeys.generateEphemeral();
        ECKey second = JwtSigningKeys.generateEphemeral();
        assertThat(first.getCurve()).isEqualTo(Curve.P_256);
        assertThat(first.getKeyID()).isNotEqualTo(second.getKeyID());
    }

    @Test
    void startupFailsWithoutAKeyFileUnlessAThrowAwayKeyIsAllowed() throws Exception {
        JwtConfig config = new JwtConfig();
        assertThatThrownBy(() -> config.jwtSigningKey(properties(null, false)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("APP_SECURITY_JWT_PRIVATE_KEY_FILE");
        assertThat(config.jwtSigningKey(properties(null, true)).isPrivate()).isTrue();

        KeyPair pair = generate("secp256r1");
        Path file = writeKeyFile(pair);
        // A configured file always wins, also where a throw-away key would be allowed.
        ECKey fromFile = config.jwtSigningKey(properties(file.toString(), true));
        assertThat(fromFile.toECPublicKey().getW()).isEqualTo(((ECPublicKey) pair.getPublic()).getW());
    }

    private static AuthProperties properties(String keyFile, boolean ephemeralAllowed) {
        return new AuthProperties("https://spa.test.invalid", true, false,
                new AuthProperties.Jwt("issuer", "audience", Duration.ofMinutes(10), Duration.ofHours(8),
                        Duration.ofMinutes(30), Duration.ofSeconds(30), keyFile, ephemeralAllowed),
                new AuthProperties.Lockout(5, Duration.ofMinutes(15)));
    }

    private static KeyPair generate(String curve) throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new ECGenParameterSpec(curve));
        return generator.generateKeyPair();
    }

    private Path writeKeyFile(KeyPair pair) throws Exception {
        String body = Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII))
                .encodeToString(pair.getPrivate().getEncoded());
        return Files.writeString(dir.resolve("signing-key.pem"), body + "\n", StandardCharsets.US_ASCII);
    }
}
