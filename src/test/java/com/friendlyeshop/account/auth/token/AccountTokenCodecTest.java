package com.friendlyeshop.account.auth.token;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;

class AccountTokenCodecTest {
    private final AccountTokenCodec codec = new AccountTokenCodec();

    @Test
    void generatesUrlSafeTokensOfExpectedLength() {
        String token = codec.generate();

        assertThat(token).hasSize(43).matches("^[A-Za-z0-9_-]+$");
    }

    @Test
    void generatesDifferentTokens() {
        assertThat(codec.generate()).isNotEqualTo(codec.generate());
    }

    @Test
    void hashesWithStableSha256HexAndNeverContainsTheRawToken() {
        String rawToken = codec.generate();

        String hash = codec.hash(rawToken);

        assertThat(hash).isEqualTo(codec.hash(rawToken)).matches("^[0-9a-f]{64}$");
        assertThat(hash).doesNotContain(rawToken);
        assertThat(codec.hash("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }
}
