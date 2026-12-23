package com.dymun.pricealert.watchlist.entity;

import com.dymun.pricealert.game.entity.Game;
import com.dymun.pricealert.user.entity.User;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "watchlist",
        uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "game_id"})
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Watchlist {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "game_id", nullable = false)
    private Game game;

    @Column(nullable = false)
    private Integer targetPrice;

    @Column(nullable = false)
    private Boolean isBelowTarget = false;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    // 배치가 마지막으로 확인한 스팀 현재가 (실시간 가격이 아니라 lastCheckedAt 시점의 값, 아직 확인 전이면 null)
    private Integer currentPrice;

    // 배치가 마지막으로 확인한 스팀 정가 (목표가 슬라이더의 기준, 아직 확인 전이면 null)
    private Integer regularPrice;

    // 배치가 마지막으로 확인한 스토어 구매 링크 (찜 목록의 "스토어에서 보기"용, 아직 확인 전이면 null)
    @Column(length = 500)
    private String dealUrl;

    // 배치가 마지막으로 가격을 확인한 시각 (아직 확인 전이면 null)
    private LocalDateTime lastCheckedAt;

    public Watchlist(User user, Game game, Integer targetPrice) {
        this.user = user;
        this.game = game;
        this.targetPrice = targetPrice;
        this.isBelowTarget = false;
        this.createdAt = LocalDateTime.now();
    }

    // 목표가 변경 (게임 상세 화면에서 수정): 새 목표가는 새 알림 조건이므로 isBelowTarget을 초기화해서, 다음 가격 확인 때 처음부터 다시 판단
    public void changeTargetPrice(Integer newTargetPrice) {
        this.targetPrice = newTargetPrice;
        this.isBelowTarget = false;
    }

    // 배치가 가격을 확인할 때마다 저장해 두는 메서드 (찜 목록 화면은 ITAD 대신 이 저장된 값을 보여줌)
    public void updateCurrentPrice(Integer price) {
        this.currentPrice = price;
        this.lastCheckedAt = LocalDateTime.now();
    }

    // 배치가 가격을 확인할 때 정가도 저장 (정가를 모르면 기존 값을 그대로 둠)
    public void updateRegularPrice(Integer price) {
        if (price != null) {
            this.regularPrice = price;
        }
    }

    // 배치가 가격을 확인할 때 구매 링크도 저장 (링크를 모르면 기존 값을 그대로 둠)
    public void updateDealUrl(String url) {
        if (url != null && !url.isBlank()) {
            this.dealUrl = url;
        }
    }

    // 목표가 이하로 떨어졌을 때 (알림 발송 시 호출)
    public void markBelowTarget() {
        this.isBelowTarget = true;
    }

    // 다시 목표가 위로 올라갔을 때 (다음 할인 때 재알림 가능하도록 초기화)
    public void markAboveTarget() {
        this.isBelowTarget = false;
    }

}
