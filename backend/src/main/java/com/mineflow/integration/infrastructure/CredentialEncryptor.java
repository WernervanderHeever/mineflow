package com.mineflow.integration.infrastructure;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mineflow.common.config.MineflowProperties;

import org.springframework.stereotype.Component;

/**
 * AES-256-GCM encryption for integration credentials. The key comes from configuration
 * (MINEFLOW_CREDENTIAL_KEY, 32 random bytes base64) and should be supplied by a secrets manager in
 * production. Ciphertexts are prefixed with a key version to allow rotation (see ADR-0008).
 */
@Component
public class CredentialEncryptor {

    private static final String VERSION_PREFIX = "v1:";
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final SecretKey key;
    private final ObjectMapper objectMapper;
    private final SecureRandom random = new SecureRandom();

    public CredentialEncryptor(MineflowProperties properties, ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        String configured = properties.security().credentialKey();
        if (configured == null || configured.isBlank()) {
            this.key = null;
        } else {
            byte[] bytes = Base64.getDecoder().decode(configured.trim());
            if (bytes.length != 32) {
                throw new IllegalStateException("mineflow.security.credential-key must be 32 bytes (base64 encoded)");
            }
            this.key = new SecretKeySpec(bytes, "AES");
        }
    }

    public String encrypt(Map<String, String> credentials) {
        if (credentials == null || credentials.isEmpty()) {
            return null;
        }
        try {
            byte[] plaintext = objectMapper.writeValueAsBytes(credentials);
            byte[] iv = new byte[IV_BYTES];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, requireKey(), new GCMParameterSpec(TAG_BITS, iv));
            byte[] ciphertext = cipher.doFinal(plaintext);
            byte[] combined = ByteBuffer.allocate(iv.length + ciphertext.length).put(iv).put(ciphertext).array();
            return VERSION_PREFIX + Base64.getEncoder().encodeToString(combined);
        } catch (GeneralSecurityException | java.io.IOException e) {
            throw new IllegalStateException("Could not encrypt integration credentials", e);
        }
    }

    public Map<String, String> decrypt(String encrypted) {
        if (encrypted == null || encrypted.isBlank()) {
            return Map.of();
        }
        if (!encrypted.startsWith(VERSION_PREFIX)) {
            throw new IllegalStateException("Unsupported credential format");
        }
        try {
            byte[] combined = Base64.getDecoder().decode(encrypted.substring(VERSION_PREFIX.length()));
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, requireKey(), new GCMParameterSpec(TAG_BITS, combined, 0, IV_BYTES));
            byte[] plaintext = cipher.doFinal(combined, IV_BYTES, combined.length - IV_BYTES);
            return objectMapper.readValue(new String(plaintext, StandardCharsets.UTF_8),
                    new TypeReference<Map<String, String>>() {
                    });
        } catch (GeneralSecurityException | java.io.IOException e) {
            throw new IllegalStateException("Could not decrypt integration credentials", e);
        }
    }

    private SecretKey requireKey() {
        if (key == null) {
            throw new IllegalStateException(
                    "mineflow.security.credential-key (MINEFLOW_CREDENTIAL_KEY) must be configured to store credentials");
        }
        return key;
    }
}
