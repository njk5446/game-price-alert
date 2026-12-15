package com.dymun.pricealert.notification.entity;

import com.dymun.pricealert.game.entity.Game;
import com.dymun.pricealert.user.entity.User;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "notifications")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne
    @JoinColumn(name = "game_id", nullable = false)
    private Game game;

    @Column(nullable = false)
    private Integer priceAtNotification;

    // 발송 상태: 알림은 먼저 PENDING으로 기록하고, 메일 발송에 성공하면 SENT로 바꿈
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private NotificationStatus status;

    // 메일 발송에 실패한 횟수
    @Column(nullable = false)
    private Integer attemptCount;

    // 스토어 구매 링크 (가격을 확인한 시점의 ITAD 딜 링크, 메일 본문에 넣음. 링크가 없으면 null)
    @Column(length = 500)
    private String dealUrl;

    // 알림이 기록된 시각 (목표가에 도달한 것을 확인한 시점)
    @Column(nullable = false)
    private LocalDateTime createdAt;

    // 메일이 실제로 발송된 시각 (아직 발송 전이면 null)
    private LocalDateTime sentAt;

    // 가장 최근 발송 실패의 오류 메시지 (실패할 때마다 덮어쓰고, 발송에 성공하면 비움)
    @Column(length = 500)
    private String errorMessage;

    public Notification(User user, Game game, Integer priceAtNotification, String dealUrl) {
        this.user = user;
        this.game = game;
        this.priceAtNotification = priceAtNotification;
        this.dealUrl = dealUrl;
        this.status = NotificationStatus.PENDING;
        this.attemptCount = 0;
        this.createdAt = LocalDateTime.now();
    }

    // 배치 발송 처리 전에 더 이상 보낼 필요가 없어졌을 때 (찜 삭제, 목표가 변경): 아직 PENDING인 알림만 취소
    public void cancel() {
        if (this.status == NotificationStatus.PENDING) {
            this.status = NotificationStatus.CANCELED;
        }
    }

    // 메일 발송에 성공했을 때 (이미 취소된 알림이면 상태를 바꾸지 않음)
    public void markSent() {
        if (this.status != NotificationStatus.PENDING) {
            return;
        }
        this.status = NotificationStatus.SENT;
        this.sentAt = LocalDateTime.now();
        this.errorMessage = null; // 성공했으니 이전 실패 메시지를 지움
    }

    // 메일 발송에 실패했을 때: 횟수를 올리고 오류를 기록, 최대 시도 횟수에 도달하면 더 이상 재시도하지 않도록 FAILED로 표시 (이미 취소된 알림이면 바꾸지 않음)
    public void recordFailure(int maxAttempts, String errorMessage) {
        if (this.status != NotificationStatus.PENDING) {
            return;
        }
        this.attemptCount++;
        this.errorMessage = truncate(errorMessage, 500);
        if (this.attemptCount >= maxAttempts) {
            this.status = NotificationStatus.FAILED;
        }
    }

    // 컬럼 길이(500)를 넘으면 DB 오류가 나서 실패 기록 자체가 실패하므로 잘라서 저장
    private String truncate(String text, int maxLength) {
        if (text == null) {
            return null;
        }
        return text.length() <= maxLength ? text : text.substring(0, maxLength);
    }
}
