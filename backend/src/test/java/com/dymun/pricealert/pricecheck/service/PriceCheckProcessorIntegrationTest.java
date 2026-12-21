package com.dymun.pricealert.pricecheck.service;

import com.dymun.pricealert.account.service.AccountService;
import com.dymun.pricealert.game.entity.Game;
import com.dymun.pricealert.game.repository.GameRepository;
import com.dymun.pricealert.notification.entity.Notification;
import com.dymun.pricealert.notification.entity.NotificationStatus;
import com.dymun.pricealert.notification.repository.NotificationRepository;
import com.dymun.pricealert.notification.service.NotificationService;
import com.dymun.pricealert.user.entity.User;
import com.dymun.pricealert.user.repository.UserRepository;
import com.dymun.pricealert.watchlist.entity.Watchlist;
import com.dymun.pricealert.watchlist.repository.WatchlistRepository;
import com.dymun.pricealert.watchlist.service.WatchlistService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;

@SpringBootTest(properties = {
        "pricecheck.cron=-", "notification.cron=-",
        "itad.api.key=test", "spring.mail.username=test@example.com", "spring.mail.password=test",
        "jwt.secret=0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
        // 연결 설정이 누락되어도 기존 DB에 접속하지 않도록 한다.
        "spring.datasource.url=jdbc:invalid:test"
})
@Testcontainers
class PriceCheckProcessorIntegrationTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16");

    @Autowired
    DataSource dataSource;

    @Autowired
    PriceCheckProcessor processor;

    @Autowired
    UserRepository userRepository;

    @Autowired
    GameRepository gameRepository;

    @Autowired
    WatchlistRepository watchlistRepository;

    @Autowired
    NotificationRepository notificationRepository;

    @MockitoSpyBean
    NotificationService notificationService;

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void 목표가_수정과_가격_확인이_겹쳐도_새_목표가와_현재가가_유지되고_대기_알림은_없다(
            boolean editFirst, @Autowired WatchlistService service,
            @Autowired TransactionTemplate tx, @Autowired JdbcTemplate jdbc) throws Exception {
        User user = userRepository.save(new User("overlap-" + editFirst + "@example.com", "pw"));
        Game game = gameRepository.save(new Game(UUID.randomUUID(), "Test Game", null, null));
        Long id = watchlistRepository.save(new Watchlist(user, game, 10_000)).getId();
        Runnable edit = () -> service.updateTargetPrice(user.getId(), id, 5_000);
        Runnable check = () -> processor.process(id, 9_000, 20_000, "https://itad.link/test");

        runWithLockWait(editFirst ? edit : check, editFirst ? check : edit, tx, jdbc);

        Watchlist saved = watchlistRepository.findById(id).orElseThrow();
        assertThat(saved.getTargetPrice()).isEqualTo(5_000);
        assertThat(saved.getCurrentPrice()).isEqualTo(9_000);
        assertThat(saved.getIsBelowTarget()).isFalse();
        assertThat(notificationRepository.findByUserIdAndGameIdAndStatus(
                user.getId(), game.getId(), NotificationStatus.PENDING)).isEmpty();
        assertThat(notificationRepository.findByUserIdAndGameIdAndStatus(
                user.getId(), game.getId(), NotificationStatus.CANCELED)).hasSize(editFirst ? 0 : 1);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void 회원_탈퇴와_가격_확인이_겹쳐도_회원과_찜과_알림이_남지_않는다(
            boolean checkFirst, @Autowired AccountService accounts, @Autowired PasswordEncoder encoder,
            @Autowired TransactionTemplate tx, @Autowired JdbcTemplate jdbc) throws Exception {
        User user = userRepository.save(new User("withdraw-" + checkFirst + "@example.com", encoder.encode("pw")));
        Game game = gameRepository.save(new Game(UUID.randomUUID(), "Test Game", null, null));
        Long id = watchlistRepository.save(new Watchlist(user, game, 10_000)).getId();
        Runnable withdraw = () -> accounts.deleteAccount(user.getId(), "pw");
        Runnable check = () -> processor.process(id, 9_000, 20_000, "https://itad.link/test");

        runWithLockWait(checkFirst ? check : withdraw, checkFirst ? withdraw : check, tx, jdbc);

        assertThat(userRepository.existsById(user.getId())).isFalse();
        assertThat(watchlistRepository.existsById(id)).isFalse();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notifications WHERE user_id = ?",
                Long.class, user.getId())).isZero();
    }

    private void runWithLockWait(Runnable first, Runnable waiting, TransactionTemplate tx, JdbcTemplate jdbc)
            throws Exception {
        try (var pool = Executors.newSingleThreadExecutor()) {
            // 첫 작업의 커밋을 늦춰 두 번째 작업이 실제 DB 잠금을 기다리는지 확인한다.
            var second = tx.execute(status -> {
                first.run();
                var task = pool.submit(waiting);
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
                while (!task.isDone() && System.nanoTime() < deadline) {
                    if (Boolean.TRUE.equals(jdbc.queryForObject("""
                            SELECT EXISTS (SELECT 1 FROM pg_locks
                            WHERE NOT granted AND pg_backend_pid() = ANY(pg_blocking_pids(pid)))
                            """, Boolean.class))) {
                        return task;
                    }
                    java.util.concurrent.locks.LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(20));
                }
                throw new AssertionError("두 번째 작업의 잠금 대기를 확인하지 못했습니다.");
            });
            second.get(10, TimeUnit.SECONDS);
        }
    }

    @Test
    void 스프링이_테스트용_PostgreSQL에_연결된다() throws SQLException {
        try (Connection connection = dataSource.getConnection()) {
            assertThat(connection.getMetaData().getURL()).isEqualTo(postgres.getJdbcUrl());
        }
    }

    @Test
    void 목표가_이하로_떨어지면_찜_가격을_변경하고_대기_알림을_저장한다() {
        // Given
        User user = userRepository.save(new User("price-drop@example.com", "pw"));
        Game game = gameRepository.save(new Game(UUID.randomUUID(), "Stardew Valley", null, null));
        Watchlist watchlist = new Watchlist(user, game, 10_000);
        watchlist.updateCurrentPrice(15_000);
        watchlist.updateRegularPrice(20_000);
        watchlist.updateDealUrl("https://itad.link/old");
        Long watchlistId = watchlistRepository.save(watchlist).getId();
        String newDealUrl = "https://itad.link/new";

        // When
        processor.process(watchlistId, 9_000, 18_000, newDealUrl);

        // Then: process()의 트랜잭션이 끝난 뒤 DB에서 다시 조회한다.
        Watchlist updated = watchlistRepository.findById(watchlistId).orElseThrow();
        assertThat(updated.getCurrentPrice()).isEqualTo(9_000);
        assertThat(updated.getRegularPrice()).isEqualTo(18_000);
        assertThat(updated.getDealUrl()).isEqualTo(newDealUrl);
        assertThat(updated.getIsBelowTarget()).isTrue();

        List<Notification> pending = notificationRepository.findByUserIdAndGameIdAndStatus(
                user.getId(), game.getId(), NotificationStatus.PENDING);
        assertThat(pending).hasSize(1);
        assertThat(pending.getFirst().getPriceAtNotification()).isEqualTo(9_000);
        assertThat(pending.getFirst().getDealUrl()).isEqualTo(newDealUrl);
    }

    @Test
    void 알림_저장_직후_예외가_발생하면_가격_변경과_알림_저장이_함께_롤백된다() {
        // Given
        User user = userRepository.save(new User("rollback@example.com", "pw"));
        Game game = gameRepository.save(new Game(UUID.randomUUID(), "Stardew Valley", null, null));
        Watchlist watchlist = new Watchlist(user, game, 10_000);
        watchlist.updateCurrentPrice(15_000);
        watchlist.updateRegularPrice(20_000);
        watchlist.updateDealUrl("https://itad.link/old");
        Long watchlistId = watchlistRepository.save(watchlist).getId();
        String newDealUrl = "https://itad.link/new";

        // 실제 알림 저장과 찜 UPDATE를 실행한 뒤, 커밋 전에 실패시킨다.
        IllegalStateException failure = new IllegalStateException("알림 저장 직후 테스트 예외");
        doAnswer(invocation -> {
            invocation.callRealMethod();
            watchlistRepository.flush();
            throw failure;
        }).when(notificationService).createPending(any(), any(), eq(9_000), eq(newDealUrl));

        // When
        assertThatThrownBy(() -> processor.process(watchlistId, 9_000, 18_000, newDealUrl))
                .isSameAs(failure);

        // Then
        Watchlist unchanged = watchlistRepository.findById(watchlistId).orElseThrow();
        assertThat(unchanged.getCurrentPrice()).isEqualTo(15_000);
        assertThat(unchanged.getRegularPrice()).isEqualTo(20_000);
        assertThat(unchanged.getDealUrl()).isEqualTo("https://itad.link/old");
        assertThat(unchanged.getIsBelowTarget()).isFalse();
        assertThat(notificationRepository.findByUserIdAndGameIdAndStatus(
                user.getId(), game.getId(), NotificationStatus.PENDING)).isEmpty();
    }
}
