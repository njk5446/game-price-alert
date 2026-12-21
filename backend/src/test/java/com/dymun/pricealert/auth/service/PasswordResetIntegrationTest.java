package com.dymun.pricealert.auth.service;

import com.dymun.pricealert.account.service.AccountService;
import com.dymun.pricealert.email.entity.EmailVerification;
import com.dymun.pricealert.email.repository.EmailVerificationRepository;
import com.dymun.pricealert.global.exception.BadRequestException;
import com.dymun.pricealert.user.entity.User;
import com.dymun.pricealert.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static com.dymun.pricealert.email.entity.VerificationPurpose.PASSWORD_RESET;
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
class PasswordResetIntegrationTest {
    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16");

    @Autowired
    AuthService authService;
    @Autowired
    UserRepository users;
    @Autowired
    EmailVerificationRepository verifications;
    @Autowired
    PasswordEncoder encoder;

    private String issueToken(String email) {
        users.save(new User(email, encoder.encode("OldPass1!")));
        verifications.save(new EmailVerification(email, PASSWORD_RESET, "123456",
                LocalDateTime.now(), Duration.ofMinutes(5)));
        return authService.verifyPasswordResetCode(email, "123456");
    }

    @Test
    void 탈퇴한_이메일의_인증만_삭제하고_재가입_후_이전_재설정_토큰을_거부한다(@Autowired AccountService accounts) {
        String email = "rejoin@example.com";
        String oldToken = issueToken(email);
        String otherEmail = "remaining@example.com";
        String otherToken = issueToken(otherEmail);
        verifications.save(new EmailVerification(email, SIGNUP, "654321",
                LocalDateTime.now(), Duration.ofMinutes(5)));

        accounts.deleteAccount(users.findByEmail(email).orElseThrow().getId(), "OldPass1!");

        assertThat(verifications.findByEmailAndPurpose(email, SIGNUP)).isEmpty();
        assertThat(verifications.findByEmailAndPurpose(email, PASSWORD_RESET)).isEmpty();
        assertThat(verifications.findByEmailAndPurpose(otherEmail, PASSWORD_RESET).orElseThrow()
                .matchesProofToken(otherToken)).isTrue();

        verifications.save(new EmailVerification(email, SIGNUP, "123456",
                LocalDateTime.now(), Duration.ofMinutes(5)));
        authService.signUp(email, "NewPass1!", authService.verifySignupCode(email, "123456"));
        assertThatThrownBy(() -> authService.resetPassword(email, oldToken, "OtherPass1!"))
                .isInstanceOf(BadRequestException.class);
        assertThat(encoder.matches("NewPass1!", users.findByEmail(email).orElseThrow().getPassword())).isTrue();
    }

    @Test
    void 비밀번호_변경에_실패하면_토큰이_남고_같은_토큰으로_재시도할_수_있다(@Autowired JdbcTemplate jdbc) {
        String email = "rollback@example.com";
        String token = issueToken(email);
        // 테스트 DB에서 이 회원의 비밀번호 변경만 실패시킨다.
        jdbc.execute("ALTER TABLE users ADD CONSTRAINT reject_reset CHECK " +
                "(email <> 'rollback@example.com' OR password_changed_at IS NULL)");
        try {
            assertThatThrownBy(() -> authService.resetPassword(email, token, "NewPass1!"))
                    .isInstanceOf(DataIntegrityViolationException.class);
        } finally {
            jdbc.execute("ALTER TABLE users DROP CONSTRAINT reject_reset");
        }

        User unchanged = users.findByEmail(email).orElseThrow();
        assertThat(encoder.matches("OldPass1!", unchanged.getPassword())).isTrue();
        assertThat(unchanged.getPasswordChangedAt()).isNull();
        assertThat(verifications.findByEmailAndPurpose(email, PASSWORD_RESET).orElseThrow()
                .matchesProofToken(token)).isTrue();

        authService.resetPassword(email, token, "NewPass1!");
        User changed = users.findByEmail(email).orElseThrow();
        assertThat(encoder.matches("NewPass1!", changed.getPassword())).isTrue();
        assertThat(changed.getPasswordChangedAt()).isNotNull();
        assertThat(verifications.findByEmailAndPurpose(email, PASSWORD_RESET)).isEmpty();
        assertThatThrownBy(() -> authService.resetPassword(email, token, "OtherPass1!"))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void 같은_토큰으로_동시에_재설정하면_한_요청만_성공한다() throws Exception {
        String email = "concurrent@example.com";
        String token = issueToken(email);
        CyclicBarrier start = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> tryReset(start, email, token, "FirstPass1!"));
            var second = pool.submit(() -> tryReset(start, email, token, "SecondPass1!"));
            boolean firstSucceeded = first.get(15, TimeUnit.SECONDS);
            boolean secondSucceeded = second.get(15, TimeUnit.SECONDS);
            assertThat(firstSucceeded).isNotEqualTo(secondSucceeded);
            String expected = firstSucceeded ? "FirstPass1!" : "SecondPass1!";
            assertThat(encoder.matches(expected, users.findByEmail(email).orElseThrow().getPassword())).isTrue();
            assertThat(verifications.findByEmailAndPurpose(email, PASSWORD_RESET)).isEmpty();
        }
    }

    private boolean tryReset(CyclicBarrier start, String email, String token, String password) throws Exception {
        start.await(5, TimeUnit.SECONDS);
        try {
            authService.resetPassword(email, token, password);
            return true;
        } catch (BadRequestException invalidToken) {
            return false;
        }
    }
}
