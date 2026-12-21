package com.dymun.pricealert.auth.service;

import com.dymun.pricealert.email.entity.EmailVerification;
import com.dymun.pricealert.email.repository.EmailVerificationRepository;
import com.dymun.pricealert.global.exception.BadRequestException;
import com.dymun.pricealert.global.exception.ConflictException;
import com.dymun.pricealert.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Duration;
import java.time.LocalDateTime;

import static com.dymun.pricealert.email.entity.VerificationPurpose.SIGNUP;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {
        "pricecheck.cron=-", "notification.cron=-", "itad.api.key=test",
        "spring.mail.username=test@example.com", "spring.mail.password=test",
        "jwt.secret=0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
        "spring.datasource.url=jdbc:invalid:test"
})
@Testcontainers
class SignupIntegrationTest {
    private static final String PASSWORD = "Passw0rd!";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16");

    @Autowired
    AuthService authService;
    @Autowired
    EmailVerificationRepository verifications;
    @Autowired
    UserRepository users;

    // 메일 발송만 생략하고 실제 인증번호 검증을 거쳐 토큰을 받는다.
    private String issueToken(String email) {
        verifications.save(new EmailVerification(email, SIGNUP, "123456",
                LocalDateTime.now(), Duration.ofMinutes(5)));
        return authService.verifySignupCode(email, "123456");
    }

    @Test
    void 가입하면_회원이_저장되고_사용한_토큰은_다시_쓸_수_없다() {
        String email = "signup@example.com";
        String token = issueToken(email);

        authService.signUp(email, PASSWORD, token);

        assertThat(users.existsByEmail(email)).isTrue();
        assertThat(verifications.findByEmailAndPurpose(email, SIGNUP)).isEmpty();
        assertThatThrownBy(() -> authService.signUp(email, PASSWORD, token))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void 다른_이메일의_토큰은_거부하고_원래_토큰은_유지한다() {
        String email = "owner@example.com";
        String token = issueToken(email);
        String otherToken = issueToken("other@example.com");

        assertThatThrownBy(() -> authService.signUp(email, PASSWORD, otherToken))
                .isInstanceOf(BadRequestException.class);

        assertThat(users.existsByEmail(email)).isFalse();
        assertThat(verifications.findByEmailAndPurpose(email, SIGNUP).orElseThrow()
                .matchesProofToken(token)).isTrue();
    }

    @Test
    void 만료된_가입_토큰은_거부한다() {
        String email = "expired@example.com";
        String token = issueToken(email);
        EmailVerification verification = verifications.findByEmailAndPurpose(email, SIGNUP).orElseThrow();
        verification.markVerified(LocalDateTime.now().minusMinutes(11));
        verifications.save(verification);

        assertThatThrownBy(() -> authService.signUp(email, PASSWORD, token))
                .isInstanceOf(BadRequestException.class);
        assertThat(users.existsByEmail(email)).isFalse();
    }

    @Test
    void 회원_저장이_실패하면_토큰_삭제도_롤백되어_재시도할_수_있다(@Autowired JdbcTemplate jdbc) {
        String email = "rollback@example.com";
        String token = issueToken(email);
        // 테스트 DB에서만 해당 이메일의 INSERT를 실패시킨다.
        jdbc.execute("ALTER TABLE users ADD CONSTRAINT reject_signup CHECK (email <> 'rollback@example.com')");
        try {
            assertThatThrownBy(() -> authService.signUp(email, PASSWORD, token))
                    .isInstanceOf(ConflictException.class);
        } finally {
            jdbc.execute("ALTER TABLE users DROP CONSTRAINT reject_signup");
        }

        assertThat(users.existsByEmail(email)).isFalse();
        assertThat(verifications.findByEmailAndPurpose(email, SIGNUP).orElseThrow()
                .matchesProofToken(token)).isTrue();

        authService.signUp(email, PASSWORD, token);
        assertThat(users.existsByEmail(email)).isTrue();
        assertThat(verifications.findByEmailAndPurpose(email, SIGNUP)).isEmpty();
    }
}
