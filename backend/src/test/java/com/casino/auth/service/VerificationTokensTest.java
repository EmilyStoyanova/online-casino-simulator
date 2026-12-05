package com.casino.auth.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Base64;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Set;

import com.casino.auth.dto.VerificationTokenFormat;
import org.junit.jupiter.api.Test;

class VerificationTokensTest {

    @Test
    void aTokenIs256RandomBitsInBase64UrlWithoutPadding() {
        VerificationTokens.Generated generated = VerificationTokens.generate();

        assertThat(generated.token()).hasSize(43).matches(VerificationTokenFormat.PATTERN);
        assertThat(Base64.getUrlDecoder().decode(generated.token())).hasSize(32);
        assertThat(generated.hash()).hasSize(32);
    }

    @Test
    void tokensDoNotRepeat() {
        Set<String> tokens = new HashSet<>();
        for (int i = 0; i < 10_000; i++) {
            tokens.add(VerificationTokens.generate().token());
        }
        assertThat(tokens).hasSize(10_000);
    }

    @Test
    void theHashIsTheSha256OfTheToken() {
        // SHA-256("abc"), a published test vector.
        assertThat(HexFormat.of().formatHex(VerificationTokens.hash("abc")))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
        VerificationTokens.Generated generated = VerificationTokens.generate();
        assertThat(VerificationTokens.hash(generated.token())).isEqualTo(generated.hash());
    }

    @Test
    void toStringShowsNeitherTokenNorHash() {
        VerificationTokens.Generated generated = VerificationTokens.generate();
        assertThat(generated.toString()).doesNotContain(generated.token()).isEqualTo("Generated[]");
    }
}
