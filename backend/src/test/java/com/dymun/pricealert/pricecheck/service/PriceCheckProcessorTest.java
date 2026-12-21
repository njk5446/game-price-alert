package com.dymun.pricealert.pricecheck.service;

import com.dymun.pricealert.game.entity.Game;
import com.dymun.pricealert.notification.service.NotificationService;
import com.dymun.pricealert.user.entity.User;
import com.dymun.pricealert.watchlist.entity.Watchlist;
import com.dymun.pricealert.watchlist.repository.WatchlistRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PriceCheckProcessorTest {

    @Mock
    WatchlistRepository watchlistRepository;

    @Mock
    NotificationService notificationService;

    @InjectMocks
    PriceCheckProcessor processor;

    private Watchlist watchlist(int targetPrice) {
        User user = new User("a@example.com", "pw");
        Game game = new Game(UUID.randomUUID(), "Stardew Valley", null, null);
        return new Watchlist(user, game, targetPrice);
    }

    @Test
    void 목표가_이하로_새로_떨어지면_알림을_기록하고_상태를_바꾼다() {
        Watchlist w = watchlist(10000);
        when(watchlistRepository.findForUpdateById(1L)).thenReturn(Optional.of(w));

        processor.process(1L, 9000, 20000, "https://itad.link/x");

        verify(notificationService).createPending(w.getUser(), w.getGame(), 9000, "https://itad.link/x");
        assertThat(w.getIsBelowTarget()).isTrue();
        assertThat(w.getCurrentPrice()).isEqualTo(9000);
        assertThat(w.getRegularPrice()).isEqualTo(20000);
        assertThat(w.getDealUrl()).isEqualTo("https://itad.link/x");
        assertThat(w.getLastCheckedAt()).isNotNull();
    }

    @Test
    void 정가를_모르면_저장된_정가를_그대로_둔다() {
        Watchlist w = watchlist(10000);
        when(watchlistRepository.findForUpdateById(1L)).thenReturn(Optional.of(w));

        processor.process(1L, 12000, 20000, null);
        processor.process(1L, 12000, null, null);

        assertThat(w.getRegularPrice()).isEqualTo(20000);
    }

    @Test
    void 목표가와_같은_가격도_이하로_본다() {
        Watchlist w = watchlist(10000);
        when(watchlistRepository.findForUpdateById(1L)).thenReturn(Optional.of(w));

        processor.process(1L, 10000, 20000, "https://itad.link/x");

        verify(notificationService).createPending(w.getUser(), w.getGame(), 10000, "https://itad.link/x");
    }

    @Test
    void 이미_목표가_이하였다면_알림을_또_기록하지_않는다() {
        Watchlist w = watchlist(10000);
        w.markBelowTarget();
        when(watchlistRepository.findForUpdateById(1L)).thenReturn(Optional.of(w));

        processor.process(1L, 8000, 20000, "https://itad.link/x");

        verify(notificationService, never()).createPending(any(), any(), anyInt(), any());
        assertThat(w.getIsBelowTarget()).isTrue();
        assertThat(w.getCurrentPrice()).isEqualTo(8000); // 가격은 계속 갱신
    }

    @Test
    void 다시_목표가_위로_올라가면_알림_없이_상태만_초기화한다() {
        Watchlist w = watchlist(10000);
        w.markBelowTarget();
        when(watchlistRepository.findForUpdateById(1L)).thenReturn(Optional.of(w));

        processor.process(1L, 11000, 20000, "https://itad.link/x");

        verify(notificationService, never()).createPending(any(), any(), anyInt(), any());
        assertThat(w.getIsBelowTarget()).isFalse();
    }

    @Test
    void 계속_목표가보다_비싸면_가격만_기록한다() {
        Watchlist w = watchlist(10000);
        when(watchlistRepository.findForUpdateById(1L)).thenReturn(Optional.of(w));

        processor.process(1L, 12000, 20000, "https://itad.link/x");

        verify(notificationService, never()).createPending(any(), any(), anyInt(), any());
        assertThat(w.getIsBelowTarget()).isFalse();
        assertThat(w.getCurrentPrice()).isEqualTo(12000);
    }

    @Test
    void 그_사이_삭제된_찜은_건너뛴다() {
        when(watchlistRepository.findForUpdateById(1L)).thenReturn(Optional.empty());

        assertThat(processor.process(1L, 9000, 20000, "https://itad.link/x")).isFalse();

        verifyNoInteractions(notificationService);
    }
}
