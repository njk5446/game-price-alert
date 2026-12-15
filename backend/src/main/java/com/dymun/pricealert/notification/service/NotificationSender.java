package com.dymun.pricealert.notification.service;

import com.dymun.pricealert.notification.sender.Notifier;
import com.dymun.pricealert.notification.sender.EmailNotifier;
import com.dymun.pricealert.notification.entity.Notification;
import com.dymun.pricealert.game.entity.Game;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;

// 보내지 못한 알림(PENDING)을 실제로 발송하는 담당
// 트랜잭션 없이 순서만 조율한다: 목록 조회 → 메일 발송(외부 호출, 트랜잭션 밖) → 결과 기록(NotificationService의 짧은 트랜잭션)
// 알림을 먼저 DB에 확정한 뒤에 보내기 때문에, 메일은 나갔는데 DB 변경이 취소되어 같은 메일이 다시 나가는 일이 없음
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationSender {

    private final NotificationService notificationService;
    private final Notifier notifier; // 어떤 채널로 보내는지는 구현체(EmailNotifier 등)가 결정

    public void sendPending() {
        List<Notification> pendingList = notificationService.findPending();
        if (pendingList.isEmpty()) {
            return;
        }

        int successCount = 0;
        int failCount = 0;
        int skipCount = 0;
        for (Notification notification : pendingList) {
            // 목록을 읽은 뒤 취소됐을 수 있으므로 발송 직전에 최신 상태를 다시 확인 (PENDING이 아니면 건너뜀)
            if (!notificationService.isPending(notification.getId())) {
                skipCount++;
                continue;
            }

            Game game = notification.getGame();
            String subject = "[GG Alert] " + game.getTitle() + " 목표가 도달";
            String text = game.getTitle() + "이(가) " + notification.getPriceAtNotification() + "원으로 떨어졌어요. 지금 확인해보세요!";
            // 구매 링크가 있으면 본문 끝에 붙임 (없으면 기존 문구 그대로)
            if (notification.getDealUrl() != null && !notification.getDealUrl().isBlank()) {
                text += "\n\n스토어에서 보기: " + notification.getDealUrl();
            }

            // 메일 발송: 실패하면 PENDING으로 남겨서 다음 실행 때 다시 시도 (한 건이 실패해도 나머지는 계속 처리)
            try {
                notifier.send(notification.getUser().getEmail(), subject, text);
            } catch (Exception e) {
                failCount++;
                log.error("알림 발송 실패 - notificationId={}", notification.getId(), e);
                recordFailure(notification.getId(), e.getMessage());
                continue;
            }

            successCount++;
            markSent(notification.getId());
        }

        log.info("알림 발송 완료 - 대상 {}건, 성공 {}건, 실패 {}건, 취소로 건너뜀 {}건", pendingList.size(), successCount, failCount, skipCount);
    }

    // 발송 성공 기록. 메일은 이미 나갔으므로 기록이 실패해도 실패로 취급하지 않고 로그만 남긴다
    private void markSent(Long notificationId) {
        try {
            notificationService.markSent(notificationId);
        } catch (Exception e) {
            log.error("메일은 발송됐지만 상태 기록에 실패 - 다음 실행에서 같은 알림이 다시 발송될 수 있음, notificationId={}", notificationId, e);
        }
    }

    private void recordFailure(Long notificationId, String errorMessage) {
        try {
            notificationService.recordFailure(notificationId, errorMessage);
        } catch (Exception e) {
            log.error("발송 실패 기록에 실패 - notificationId={}", notificationId, e);
        }
    }
}
