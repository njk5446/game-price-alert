package com.dymun.pricealert.account.service;

import com.dymun.pricealert.email.entity.EmailVerification;
import com.dymun.pricealert.email.repository.EmailVerificationRepository;
import com.dymun.pricealert.game.entity.Game;
import com.dymun.pricealert.game.repository.GameRepository;
import com.dymun.pricealert.global.exception.BadRequestException;
import com.dymun.pricealert.notification.entity.Notification;
import com.dymun.pricealert.notification.repository.NotificationRepository;
import com.dymun.pricealert.user.entity.User;
import com.dymun.pricealert.user.repository.UserRepository;
import com.dymun.pricealert.watchlist.entity.Watchlist;
import com.dymun.pricealert.watchlist.repository.WatchlistRepository;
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
import java.util.UUID;

import static com.dymun.pricealert.email.entity.VerificationPurpose.PASSWORD_RESET;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {
        "pricecheck.cron=-", "notification.cron=-", "itad.api.key=test",
        "spring.mail.username=test@example.com", "spring.mail.password=test",
        "jwt.secret=0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
        "spring.datasource.url=jdbc:invalid:test"
})
@Testcontainers
class AccountServiceIntegrationTest {
    private static final String PASSWORD = "Passw0rd!";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16");

    @Autowired AccountService accounts;
    @Autowired UserRepository users;
    @Autowired GameRepository games;
    @Autowired WatchlistRepository watches;
    @Autowired NotificationRepository notifications;
    @Autowired EmailVerificationRepository verifications;
    @Autowired PasswordEncoder encoder;

    // 테스트에 트랜잭션을 걸지 않고 탈퇴 트랜잭션이 끝난 뒤 DB를 다시 조회한다.
    @Test
    void 탈퇴한_회원의_데이터만_삭제하고_같은_게임을_찜한_다른_회원과_게임은_유지한다() {
        Game game = saveGame();
        Member target = saveMember("target@example.com", game);
        Member other = saveMember("other@example.com", game);

        accounts.deleteAccount(target.userId(), PASSWORD);

        assertThat(users.existsById(target.userId())).isFalse();
        assertThat(watches.existsById(target.watchId())).isFalse();
        assertThat(notifications.existsById(target.notificationId())).isFalse();
        assertThat(verifications.findByEmailAndPurpose(target.email(), PASSWORD_RESET)).isEmpty();
        assertMemberIntact(other);
        assertThat(games.existsById(game.getId())).isTrue();
    }

    @Test
    void 비밀번호가_틀리면_회원과_관련_기록이_모두_유지된다() {
        Member member = saveMember("wrong-password@example.com", saveGame());

        assertThatThrownBy(() -> accounts.deleteAccount(member.userId(), "wrong"))
                .isInstanceOf(BadRequestException.class);

        assertMemberIntact(member);
    }

    @Test
    void 마지막_회원_삭제가_실패하면_인증_기록과_찜과_알림_삭제도_롤백된다(@Autowired JdbcTemplate jdbc) {
        Member member = saveMember("rollback@example.com", saveGame());
        // 테스트 DB에서 이 회원만 참조해 마지막 users DELETE에서 외래 키 위반을 일으킨다.
        jdbc.execute("CREATE TABLE withdrawal_guard (user_id BIGINT REFERENCES users(id))");
        try {
            jdbc.update("INSERT INTO withdrawal_guard (user_id) VALUES (?)", member.userId());

            assertThatThrownBy(() -> accounts.deleteAccount(member.userId(), PASSWORD))
                    .isInstanceOf(DataIntegrityViolationException.class)
                    .hasStackTraceContaining("withdrawal_guard");

            assertMemberIntact(member);
        } finally {
            jdbc.execute("DROP TABLE withdrawal_guard");
        }
    }

    private Game saveGame() {
        return games.save(new Game(UUID.randomUUID(), "Stardew Valley", null, null));
    }

    private record Member(Long userId, String email, Long watchId, Long notificationId) {}

    private Member saveMember(String email, Game game) {
        User user = users.save(new User(email, encoder.encode(PASSWORD)));
        Watchlist watch = watches.save(new Watchlist(user, game, 10_000));
        Notification notification = notifications.save(new Notification(user, game, 9_000, null));
        verifications.save(new EmailVerification(email, PASSWORD_RESET, "123456",
                LocalDateTime.now(), Duration.ofMinutes(5)));
        return new Member(user.getId(), email, watch.getId(), notification.getId());
    }

    private void assertMemberIntact(Member member) {
        assertThat(users.existsById(member.userId())).isTrue();
        assertThat(watches.existsById(member.watchId())).isTrue();
        assertThat(notifications.existsById(member.notificationId())).isTrue();
        assertThat(verifications.findByEmailAndPurpose(member.email(), PASSWORD_RESET)).isPresent();
    }
}
