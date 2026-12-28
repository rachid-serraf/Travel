package com.travel.auth.security;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class JwtKeyProvider {

    private static final Logger log = LoggerFactory.getLogger(JwtKeyProvider.class);

    private final RSAKey rsaKey;
    private final RSAPublicKey publicKey;
    private final String keyId;

    public JwtKeyProvider(
            @Value("${security.jwt.private-key:}") String privateKeyValue,
            @Value("${security.jwt.public-key:}") String publicKeyValue) {
        try {
            RSAPrivateKey privateKey;
            RSAPublicKey publicKey;
            if (privateKeyValue == null || privateKeyValue.isBlank()) {
                log.warn("No JWT_PRIVATE_KEY configured; generating an ephemeral RSA key pair. "
                        + "Configure security.jwt.private-key (from Vault) for stable tokens across restarts.");
                KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
                generator.initialize(2048);
                KeyPair pair = generator.generateKeyPair();
                privateKey = (RSAPrivateKey) pair.getPrivate();
                publicKey = (RSAPublicKey) pair.getPublic();
            } else {
                privateKey = parsePrivateKey(privateKeyValue);
                publicKey = publicKeyValue == null || publicKeyValue.isBlank()
                        ? derivePublicKey(privateKey)
                        : parsePublicKey(publicKeyValue);
            }
            this.publicKey = publicKey;
            this.keyId = computeKeyId(publicKey);
            this.rsaKey = new RSAKey.Builder(publicKey)
                    .privateKey(privateKey)
                    .keyID(keyId)
                    .keyUse(KeyUse.SIGNATURE)
                    .algorithm(JWSAlgorithm.RS256)
                    .build();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to configure RSA JWT signing key", ex);
        }
    }

    public RSAKey getRsaKey() { return rsaKey; }
    public String getKeyId() { return keyId; }
    public RSAPublicKey getPublicKey() { return publicKey; }
    public RSAKey getPublicJwk() { return rsaKey.toPublicJWK(); }
    public JWKSet getPublicJwkSet() { return new JWKSet(rsaKey.toPublicJWK()); }

    private static RSAPrivateKey parsePrivateKey(String value) throws Exception {
        byte[] der = decodeKeyMaterial(value);
        return (RSAPrivateKey) KeyFactory.getInstance("RSA")
                .generatePrivate(new PKCS8EncodedKeySpec(der));
    }

    private static RSAPublicKey parsePublicKey(String value) throws Exception {
        byte[] der = decodeKeyMaterial(value);
        return (RSAPublicKey) KeyFactory.getInstance("RSA")
                .generatePublic(new X509EncodedKeySpec(der));
    }

    private static RSAPublicKey derivePublicKey(RSAPrivateKey privateKey) throws Exception {
        if (privateKey instanceof RSAPrivateCrtKey crtKey) {
            return (RSAPublicKey) KeyFactory.getInstance("RSA")
                    .generatePublic(new RSAPublicKeySpec(
                            crtKey.getModulus(), crtKey.getPublicExponent()));
        }
        throw new IllegalStateException(
                "JWT public key is required when the private key does not contain CRT parameters");
    }

    private static byte[] decodeKeyMaterial(String raw) {
        String value = raw.replace("\\n", "\n").trim();
        value = value.replaceAll("-----BEGIN [A-Z ]+-----", "")
                .replaceAll("-----END [A-Z ]+-----", "")
                .replaceAll("\\s", "");
        return Base64.getDecoder().decode(value);
    }

    private static String computeKeyId(RSAPublicKey publicKey) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(publicKey.getEncoded());
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
    }
}
