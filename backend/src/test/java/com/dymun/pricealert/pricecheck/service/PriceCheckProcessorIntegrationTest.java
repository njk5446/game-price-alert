package com.dymun.pricealert.pricecheck.service;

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
import org.junit.jupiter.api.Test;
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
