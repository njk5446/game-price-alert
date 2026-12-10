package com.dymun.pricealert.notification;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    // 해당 상태의 알림을 오래된 순으로 조회 (발송할 때 사용자 이메일과 게임 제목이 필요해서 함께 가져옴)
    @Query("SELECT n FROM Notification n JOIN FETCH n.user JOIN FETCH n.game WHERE n.status = :status ORDER BY n.id")
    List<Notification> findByStatusWithUserAndGame(@Param("status") NotificationStatus status);

    // 찜 삭제 시: 이 사용자의 이 게임 알림 중 해당 상태인 것 조회
    List<Notification> findByUserIdAndGameIdAndStatus(Long userId, Long gameId, NotificationStatus status);

    // 목표가 변경 시: 알림 가격이 새 목표가(price)보다 비싼 알림 조회 (예: 새 목표가 15000 → 18000원 알림만 나옴)
    @Query("SELECT n FROM Notification n WHERE n.user.id = :userId AND n.game.id = :gameId AND n.status = :status AND n.priceAtNotification > :price")
    List<Notification> findByUserAndGameAndStatusPriceGreaterThan(@Param("userId") Long userId,
                                                                  @Param("gameId") Long gameId,
                                                                  @Param("status") NotificationStatus status,
                                                                  @Param("price") Integer price);
}
