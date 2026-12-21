package com.dymun.pricealert.notification.service;

import com.dymun.pricealert.notification.entity.Notification;
import com.dymun.pricealert.notification.entity.NotificationStatus;
import com.dymun.pricealert.notification.repository.NotificationRepository;
import com.dymun.pricealert.game.entity.Game;
import com.dymun.pricealert.global.exception.NotFoundException;
import com.dymun.pricealert.user.entity.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

// 알림의 기록과 발송 상태 관리를 담당 (메일 발송 자체는 NotificationSender가 함)
@Service
@RequiredArgsConstructor
public class NotificationService {

    // 메일 발송에 이 횟수만큼 실패하면 더 이상 재시도하지 않음
    private static final int MAX_ATTEMPTS = 5;

    private final NotificationRepository notificationRepository;

    // 보낼 알림을 PENDING 상태로 기록 (여기서는 메일을 보내지 않음)
    // 가격 확인 배치의 트랜잭션에 참여해서, 찜의 isBelowTarget 변경과 함께 한 번에 확정됨
    public void createPending(User user, Game game, Integer priceAtNotification, String dealUrl) {
        notificationRepository.save(new Notification(user, game, priceAtNotification, dealUrl));
    }

    // 아직 보내지 못한 알림 목록
    @Transactional(readOnly = true)
    public List<Notification> findPending() {
        return notificationRepository.findByStatusWithUserAndGame(NotificationStatus.PENDING);
    }

    // 목록 조회 후 회원 탈퇴로 삭제되거나 찜 변경으로 취소된 알림은 건너뛴다.
    @Transactional(readOnly = true)
    public boolean isPending(Long notificationId) {
        return notificationRepository.existsByIdAndStatus(notificationId, NotificationStatus.PENDING);
    }

    // 메일 발송 성공을 기록
    @Transactional
    public void markSent(Long notificationId) {
        findById(notificationId).markSent();
    }

    // 메일 발송 실패를 기록 (최대 시도 횟수를 넘으면 FAILED)
    @Transactional
    public void recordFailure(Long notificationId, String errorMessage) {
        findById(notificationId).recordFailure(MAX_ATTEMPTS, errorMessage);
    }

    // 찜 삭제, 목표가 변경 시: 이 사용자의 이 게임 PENDING 알림을 모두 취소
    @Transactional
    public void cancelPending(Long userId, Long gameId) {
        List<Notification> pendingList = notificationRepository
                .findByUserIdAndGameIdAndStatus(userId, gameId, NotificationStatus.PENDING);
        for (Notification notification : pendingList) {
            notification.cancel();
        }
    }

    private Notification findById(Long notificationId) {
        return notificationRepository.findById(notificationId)
                .orElseThrow(() -> new NotFoundException("알림을 찾을 수 없습니다."));
    }
}
