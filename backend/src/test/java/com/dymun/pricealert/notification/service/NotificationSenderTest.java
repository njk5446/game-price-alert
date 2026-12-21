package com.dymun.pricealert.notification.service;

import com.dymun.pricealert.notification.sender.Notifier;
import com.dymun.pricealert.notification.entity.Notification;
import com.dymun.pricealert.notification.entity.NotificationStatus;
import com.dymun.pricealert.notification.repository.NotificationRepository;
import com.dymun.pricealert.game.entity.Game;
import com.dymun.pricealert.user.entity.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationSenderTest {

    @Mock
    NotificationService notificationService;

    @Mock
    Notifier notifier;

    @InjectMocks
    NotificationSender sender;

    // id는 DB가 붙이는 값이라 생성자로 못 넣으므로, 테스트에서는 필드를 직접 지정
    private Notification notification(Long id, String email) {
        return notification(id, email, null);
    }

    private Notification notification(Long id, String email, String dealUrl) {
        User user = new User(email, "pw");
        Game game = new Game(UUID.randomUUID(), "Stardew Valley", null, null);
        Notification n = new Notification(user, game, 9000, dealUrl);
        ReflectionTestUtils.setField(n, "id", id);
        return n;
    }

    @Test
    void 발송에_성공하면_SENT로_기록한다() {
        when(notificationService.findPending()).thenReturn(List.of(notification(1L, "a@example.com")));
        when(notificationService.isPending(1L)).thenReturn(true);

        sender.sendPending();

        verify(notifier).send(eq("a@example.com"), anyString(), anyString());
        verify(notificationService).markSent(1L);
        verify(notificationService, never()).recordFailure(anyLong(), any());
    }

    @Test
    void 구매_링크가_있으면_메일_본문에_붙인다() {
        when(notificationService.findPending()).thenReturn(List.of(notification(1L, "a@example.com", "https://itad.link/abc")));
        when(notificationService.isPending(1L)).thenReturn(true);

        sender.sendPending();

        verify(notifier).send(eq("a@example.com"), anyString(), argThat((String text) -> text.contains("https://itad.link/abc")));
    }

    @Test
    void 구매_링크가_없으면_링크_문구를_붙이지_않는다() {
        when(notificationService.findPending()).thenReturn(List.of(notification(1L, "a@example.com")));
        when(notificationService.isPending(1L)).thenReturn(true);

        sender.sendPending();

        verify(notifier).send(eq("a@example.com"), anyString(), argThat((String text) -> !text.contains("스토어에서 보기")));
    }

    @Test
    void 목록_조회_후_탈퇴한_회원의_알림이_삭제돼도_다음_회원에게_발송한다(@Mock NotificationRepository repository) {
        Notification deleted = notification(1L, "deleted@example.com");
        Notification next = notification(2L, "next@example.com");
        when(repository.findByStatusWithUserAndGame(NotificationStatus.PENDING))
                .thenReturn(List.of(deleted, next));
        when(repository.existsByIdAndStatus(1L, NotificationStatus.PENDING)).thenReturn(false);
        when(repository.existsByIdAndStatus(2L, NotificationStatus.PENDING)).thenReturn(true);
        when(repository.findById(2L)).thenReturn(Optional.of(next));

        new NotificationSender(new NotificationService(repository), notifier).sendPending();

        verify(notifier, never()).send(eq("deleted@example.com"), anyString(), anyString());
        verify(notifier).send(eq("next@example.com"), anyString(), anyString());
        assertThat(next.getStatus()).isEqualTo(NotificationStatus.SENT);
    }

    @Test
    void 발송_직전에_취소된_알림은_보내지_않고_건너뛴다() {
        when(notificationService.findPending()).thenReturn(List.of(
                notification(1L, "a@example.com"),
                notification(2L, "b@example.com")));
        when(notificationService.isPending(1L)).thenReturn(false); // 목록을 읽은 뒤 취소됨
        when(notificationService.isPending(2L)).thenReturn(true);

        sender.sendPending();

        verify(notifier, never()).send(eq("a@example.com"), anyString(), anyString());
        verify(notificationService, never()).markSent(1L);
        verify(notificationService, never()).recordFailure(eq(1L), any());
        verify(notifier).send(eq("b@example.com"), anyString(), anyString()); // 나머지는 계속 처리
        verify(notificationService).markSent(2L);
    }

    @Test
    void 한_건이_실패해도_실패를_기록하고_다음_알림은_계속_보낸다() {
        when(notificationService.findPending()).thenReturn(List.of(
                notification(1L, "a@example.com"),
                notification(2L, "b@example.com")));
        when(notificationService.isPending(1L)).thenReturn(true);
        when(notificationService.isPending(2L)).thenReturn(true);
        doThrow(new RuntimeException("SMTP 오류")).when(notifier).send(eq("a@example.com"), anyString(), anyString());

        sender.sendPending();

        verify(notificationService).recordFailure(1L, "SMTP 오류");
        verify(notificationService, never()).markSent(1L);
        verify(notifier).send(eq("b@example.com"), anyString(), anyString()); // 다음 건은 계속 처리
        verify(notificationService).markSent(2L);
    }

    @Test
    void 메일은_나갔는데_성공_기록이_실패해도_실패로_취급하지_않는다() {
        when(notificationService.findPending()).thenReturn(List.of(notification(1L, "a@example.com")));
        when(notificationService.isPending(1L)).thenReturn(true);
        doThrow(new RuntimeException("DB 오류")).when(notificationService).markSent(1L);

        assertThatCode(() -> sender.sendPending()).doesNotThrowAnyException();

        // 이미 메일이 나갔으므로 실패로 기록하면 안 됨 (재시도되어 중복 발송될 수 있음)
        verify(notificationService, never()).recordFailure(anyLong(), any());
    }

    @Test
    void 보낼_알림이_없으면_메일을_보내지_않는다() {
        when(notificationService.findPending()).thenReturn(List.of());

        sender.sendPending();

        verifyNoInteractions(notifier);
    }
}
