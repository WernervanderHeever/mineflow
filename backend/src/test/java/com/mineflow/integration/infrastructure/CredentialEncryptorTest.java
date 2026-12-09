package com.mineflow.integration.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mineflow.common.config.MineflowProperties;

import org.junit.jupiter.api.Test;

class CredentialEncryptorTest {

    private static MineflowProperties properties(String key) {
        return new MineflowProperties(
                new MineflowProperties.Security("x".repeat(40), "mineflow", Duration.ofMinutes(15), Duration.ofDays(7),
                        key, List.of()),
                null, null, null, null, null, null, null);
    }

    @Test
    void roundTripsCredentialsWithRandomIv() {
        CredentialEncryptor encryptor = new CredentialEncryptor(
                properties("dGVzdC1vbmx5LWNyZWRlbnRpYWwta2V5LTMyYnl0ZXM="), new ObjectMapper());
        Map<String, String> secret = Map.of("apiKey", "s3cr3t-value");

        String first = encryptor.encrypt(secret);
        String second = encryptor.encrypt(secret);

        assertThat(first).startsWith("v1:").doesNotContain("s3cr3t");
        assertThat(first).isNotEqualTo(second);
        assertThat(encryptor.decrypt(first)).isEqualTo(secret);
    }

    @Test
    void tamperedCiphertextIsRejected() {
        CredentialEncryptor encryptor = new CredentialEncryptor(
                properties("dGVzdC1vbmx5LWNyZWRlbnRpYWwta2V5LTMyYnl0ZXM="), new ObjectMapper());
        String encrypted = encryptor.encrypt(Map.of("apiKey", "value"));
        String tampered = encrypted.substring(0, encrypted.length() - 4) + "AAAA";
        assertThatThrownBy(() -> encryptor.decrypt(tampered)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void missingKeyFailsOnlyWhenCredentialsAreUsed() {
        CredentialEncryptor encryptor = new CredentialEncryptor(properties(null), new ObjectMapper());
        assertThat(encryptor.encrypt(Map.of())).isNull();
        assertThatThrownBy(() -> encryptor.encrypt(Map.of("apiKey", "v"))).isInstanceOf(IllegalStateException.class);
    }
}
