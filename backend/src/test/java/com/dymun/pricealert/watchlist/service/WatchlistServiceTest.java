package com.dymun.pricealert.watchlist.service;

import com.dymun.pricealert.watchlist.repository.WatchlistRepository;
import com.dymun.pricealert.watchlist.entity.Watchlist;
import com.dymun.pricealert.game.entity.Game;
import com.dymun.pricealert.game.service.GameService;
import com.dymun.pricealert.notification.service.NotificationService;
import com.dymun.pricealert.user.entity.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WatchlistServiceTest {

    private static final Long USER_ID = 1L;
    private static final Long GAME_ID = 10L;
    private static final Long WATCHLIST_ID = 100L;

    @Mock
    WatchlistRepository watchlistRepository;

    @Mock
    GameService gameService;

    @Mock
    AddWatchProcessor addWatchProcessor;

    @Mock
    NotificationService notificationService;

    @InjectMocks
    WatchlistService watchlistService;

    // id는 DB가 붙이는 값이라 생성자로 못 넣으므로, 테스트에서는 필드를 직접 지정
    private Watchlist watchlist(int targetPrice) {
        User user = new User("a@example.com", "pw");
        ReflectionTestUtils.setField(user, "id", USER_ID);
        Game game = new Game(UUID.randomUUID(), "Stardew Valley", null, null);
        ReflectionTestUtils.setField(game, "id", GAME_ID);
        Watchlist watchlist = new Watchlist(user, game, targetPrice);
        watchlist.markBelowTarget(); // 이미 알림을 만든 상태
        when(watchlistRepository.findForUpdateById(WATCHLIST_ID)).thenReturn(Optional.of(watchlist));
        return watchlist;
    }

    @Test
    void 목표가가_바뀌면_목표가를_바꾸고_대기_알림을_취소하고_알림_상태를_초기화한다() {
        Watchlist watchlist = watchlist(800);

        watchlistService.updateTargetPrice(USER_ID, WATCHLIST_ID, 750);

        assertThat(watchlist.getTargetPrice()).isEqualTo(750);
        assertThat(watchlist.getIsBelowTarget()).isFalse();
        verify(notificationService).cancelPending(USER_ID, GAME_ID);
    }

    @Test
    void 같은_목표가로_저장하면_아무것도_바꾸지_않는다() {
        Watchlist watchlist = watchlist(800);

        watchlistService.updateTargetPrice(USER_ID, WATCHLIST_ID, 800);

        assertThat(watchlist.getTargetPrice()).isEqualTo(800);
        assertThat(watchlist.getIsBelowTarget()).isTrue(); // 초기화되지 않음
        verify(notificationService, never()).cancelPending(anyLong(), any());
    }

    @Test
    void 찜을_삭제하면_그_게임의_대기_알림을_취소한다() {
        Watchlist watchlist = watchlist(800);

        watchlistService.removeWatch(USER_ID, WATCHLIST_ID);

        verify(watchlistRepository).delete(watchlist);
        verify(notificationService).cancelPending(USER_ID, GAME_ID);
    }
}
