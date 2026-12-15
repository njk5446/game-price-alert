package com.dymun.pricealert.notification.scheduler;

import com.dymun.pricealert.notification.service.NotificationSender;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// 알림 발송을 "언제" 실행할지 담당: 가격 체크와 별개로 짧은 주기로 돌면서, 보내지 못한 알림(PENDING)을 발송하고 실패한 알림은 재시도
// 스케줄러는 기본적으로 한 스레드라서, 같은 서버에서 이 작업이 자기 자신이나 가격 체크와 겹쳐서 동시에 실행되지 않음 (서버를 여러 대로 늘리면 별도 잠금이 필요)
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationScheduler {

    private final NotificationSender notificationSender;

//    @Scheduled(cron = "*/10 * * * * *") // 매 10초마다 테스트용으로
//    @Scheduled(cron = "0 */5 * * * *")  // 5분마다
    @Scheduled(cron = "${notification.cron}") // 5분마다
    public void sendPending() {
        try {
            notificationSender.sendPending();
        } catch (Exception e) {
            log.error("알림 발송 단계 실패", e);
        }
    }
}
