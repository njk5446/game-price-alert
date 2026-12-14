package com.dymun.pricealert.emailverification;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

// 시간이 얽힌 규칙(만료, 재발송 간격, 인증 유효 시간)을 기다리지 않고 검증
// 엔티티가 현재 시각을 직접 읽지 않고 바깥에서 받기 때문에, 시각을 마음대로 정해 넘길 수 있음
class EmailVerificationTest {

    private static final LocalDateTime SENT_AT = LocalDateTime.of(2026, 12, 14, 10, 0, 0);
    private static final Duration VALID_FOR = Duration.ofMinutes(5);
    private static final Duration COOLDOWN = Duration.ofSeconds(30);

    private EmailVerification newVerification() {
        return new EmailVerification("a@example.com", "123456", SENT_AT, VALID_FOR);
    }

    @Test
    void 유효_시간_안에는_만료되지_않는다() {
        EmailVerification verification = newVerification();

        assertThat(verification.isExpired(SENT_AT.plusMinutes(4))).isFalse();
        assertThat(verification.isExpired(SENT_AT.plusMinutes(5))).isFalse(); // 마감 시각 정각까지는 유효
    }

    @Test
    void 유효_시간이_지나면_만료된다() {
        assertThat(newVerification().isExpired(SENT_AT.plusMinutes(5).plusSeconds(1))).isTrue();
    }

    @Test
    void 재발송_간격이_지나기_전에는_다시_보낼_수_없다() {
        assertThat(newVerification().canResend(SENT_AT.plusSeconds(29), COOLDOWN)).isFalse();
    }

    @Test
    void 재발송_간격이_지나면_다시_보낼_수_있다() {
        assertThat(newVerification().canResend(SENT_AT.plusSeconds(30), COOLDOWN)).isTrue();
    }

    @Test
    void 번호가_같으면_일치한다() {
        EmailVerification verification = newVerification();

        assertThat(verification.matches("123456")).isTrue();
        assertThat(verification.matches("654321")).isFalse();
    }

    @Test
    void 틀린_횟수가_한도에_이르면_잠긴다() {
        EmailVerification verification = newVerification();

        for (int i = 0; i < 4; i++) {
            verification.recordFailedAttempt();
        }
        assertThat(verification.isLocked(5)).isFalse(); // 4번 틀림: 아직 한 번 남음

        verification.recordFailedAttempt();
        assertThat(verification.isLocked(5)).isTrue(); // 5번 틀림: 잠김
    }

    @Test
    void 인증하기_전에는_인증된_상태가_아니다() {
        assertThat(newVerification().isVerifiedWithin(SENT_AT, Duration.ofMinutes(10))).isFalse();
    }

    @Test
    void 인증한_뒤_유효_시간_안에만_인증된_상태다() {
        EmailVerification verification = newVerification();
        LocalDateTime verifiedAt = SENT_AT.plusMinutes(1);
        verification.markVerified(verifiedAt);
        Duration validFor = Duration.ofMinutes(10);

        assertThat(verification.isVerifiedWithin(verifiedAt.plusMinutes(9).plusSeconds(59), validFor)).isTrue();
        assertThat(verification.isVerifiedWithin(verifiedAt.plusMinutes(10), validFor)).isFalse();
    }

    // 번호를 다시 받으면 이전 시도와 인증 결과는 모두 무효가 되어야 함
    @Test
    void 번호를_다시_발급하면_상태가_처음으로_돌아간다() {
        EmailVerification verification = newVerification();
        for (int i = 0; i < 5; i++) {
            verification.recordFailedAttempt();
        }
        verification.markVerified(SENT_AT.plusMinutes(1));

        LocalDateTime reissuedAt = SENT_AT.plusMinutes(3);
        verification.reissue("999999", reissuedAt, VALID_FOR);

        assertThat(verification.isLocked(5)).isFalse();
        assertThat(verification.isVerifiedWithin(reissuedAt, Duration.ofMinutes(10))).isFalse();
        assertThat(verification.matches("999999")).isTrue();
        assertThat(verification.matches("123456")).isFalse();
        assertThat(verification.isExpired(reissuedAt.plusMinutes(5).plusSeconds(1))).isTrue(); // 만료는 새로 보낸 시각 기준
        assertThat(verification.canResend(reissuedAt.plusSeconds(29), COOLDOWN)).isFalse(); // 재발송 간격도 새로 보낸 시각 기준
    }
}
