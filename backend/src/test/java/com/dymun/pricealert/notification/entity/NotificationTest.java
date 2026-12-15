package com.dymun.pricealert.notification.entity;

import com.dymun.pricealert.game.entity.Game;
import com.dymun.pricealert.user.entity.User;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class NotificationTest {

    private Notification newNotification() {
        User user = new User("a@example.com", "pw");
        Game game = new Game(UUID.randomUUID(), "Stardew Valley", null, null);
        return new Notification(user, game, 9000, null);
    }

    @Test
    void 새_알림은_PENDING_상태로_시작한다() {
        Notification n = newNotification();

        assertThat(n.getStatus()).isEqualTo(NotificationStatus.PENDING);
        assertThat(n.getAttemptCount()).isZero();
        assertThat(n.getSentAt()).isNull();
        assertThat(n.getErrorMessage()).isNull();
        assertThat(n.getCreatedAt()).isNotNull();
    }

    @Test
    void 발송에_성공하면_SENT가_되고_보낸_시각이_기록되고_오류메시지가_지워진다() {
        Notification n = newNotification();
        n.recordFailure(5, "SMTP 오류");

        n.markSent();

        assertThat(n.getStatus()).isEqualTo(NotificationStatus.SENT);
        assertThat(n.getSentAt()).isNotNull();
        assertThat(n.getErrorMessage()).isNull();
    }

    @Test
    void 발송에_실패하면_횟수가_늘고_오류메시지가_기록되지만_아직_PENDING이다() {
        Notification n = newNotification();

        n.recordFailure(5, "SMTP 오류");

        assertThat(n.getAttemptCount()).isEqualTo(1);
        assertThat(n.getErrorMessage()).isEqualTo("SMTP 오류");
        assertThat(n.getStatus()).isEqualTo(NotificationStatus.PENDING);
    }

    @Test
    void 최대_시도횟수에_도달하면_FAILED가_된다() {
        Notification n = newNotification();

        for (int i = 0; i < 4; i++) {
            n.recordFailure(5, "오류");
        }
        assertThat(n.getStatus()).isEqualTo(NotificationStatus.PENDING); // 4번째까지는 아직 재시도 대상

        n.recordFailure(5, "오류"); // 5번째
        assertThat(n.getStatus()).isEqualTo(NotificationStatus.FAILED);
    }

    @Test
    void 오류메시지는_500자로_잘려서_저장된다() {
        Notification n = newNotification();

        n.recordFailure(5, "가".repeat(600));

        assertThat(n.getErrorMessage()).hasSize(500);
    }

    @Test
    void 오류메시지가_null이어도_실패를_기록할_수_있다() {
        Notification n = newNotification();

        n.recordFailure(5, null);

        assertThat(n.getAttemptCount()).isEqualTo(1);
        assertThat(n.getErrorMessage()).isNull();
    }
}
