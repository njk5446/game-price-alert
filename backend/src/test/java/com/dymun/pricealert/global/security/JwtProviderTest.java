package com.dymun.pricealert.global.security;

import com.dymun.pricealert.global.config.JwtProperties;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class JwtProviderTest {

    private JwtProvider provider() {
        JwtProperties properties = new JwtProperties();
        properties.setSecret("test-secret-test-secret-test-secret-1234");
        properties.setExpiration(Duration.ofMinutes(30));
        return new JwtProvider(properties);
    }

    @Test
    void 발급한_토큰에서_사용자_id를_꺼낼_수_있다() {
        JwtProvider provider = provider();

        assertThat(provider.getUserId(provider.createToken(7L))).isEqualTo(7L);
    }

    @Test
    void 발급한_토큰에는_발급_시각이_담긴다() {
        JwtProvider provider = provider();
        Instant before = Instant.now().minusSeconds(2); // JWT는 초 단위라 오차를 둠

        Instant issuedAt = provider.getIssuedAt(provider.createToken(7L));

        assertThat(issuedAt).isBetween(before, Instant.now().plusSeconds(2));
    }
}
