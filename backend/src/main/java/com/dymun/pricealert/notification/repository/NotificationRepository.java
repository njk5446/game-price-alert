package com.dymun.pricealert.notification.repository;

import com.dymun.pricealert.notification.entity.Notification;
import com.dymun.pricealert.notification.entity.NotificationStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    boolean existsByIdAndStatus(Long id, NotificationStatus status);

    // 해당 상태의 알림을 오래된 순으로 조회 (발송할 때 사용자 이메일과 게임 제목이 필요해서 함께 가져옴)
    @Query("SELECT n FROM Notification n JOIN FETCH n.user JOIN FETCH n.game WHERE n.status = :status ORDER BY n.id")
    List<Notification> findByStatusWithUserAndGame(@Param("status") NotificationStatus status);

    // 회원 탈퇴: 이 사용자의 알림 기록을 한 번에 삭제 (사용자를 가리키는 외래 키라 사용자보다 먼저 지워야 함)
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM Notification n WHERE n.user.id = :userId")
    void deleteByUserId(@Param("userId") Long userId);

    // 찜 삭제, 목표가 변경 시: 이 사용자의 이 게임 알림 중 해당 상태인 것 조회
    List<Notification> findByUserIdAndGameIdAndStatus(Long userId, Long gameId, NotificationStatus status);
}
