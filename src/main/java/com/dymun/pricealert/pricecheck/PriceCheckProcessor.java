package com.dymun.pricealert.pricecheck;

import com.dymun.pricealert.notification.NotificationService;
import com.dymun.pricealert.watchlist.Watchlist;
import com.dymun.pricealert.watchlist.WatchlistRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

// 찜 한 건의 가격 처리를 담당: 한 건마다 별도 트랜잭션으로 처리해서, 한 건이 실패해도 다른 건에 영향이 없게 함
// PriceCheckService 안의 메서드로 두면 같은 클래스 안에서 호출하게 되어 @Transactional이 적용되지 않으므로 별도 빈으로 분리
@Component
@RequiredArgsConstructor
public class PriceCheckProcessor {

    private final WatchlistRepository watchlistRepository;
    private final NotificationService notificationService;

    // 목표가와 현재가를 비교해서, 알림 발송 여부와 상태(isBelowTarget)를 결정
    // 알림 저장/발송이 실패하면 이 한 건의 변경만 롤백되고, 다음 배치 때 다시 시도됨
    @Transactional
    public void process(Long watchlistId, Integer currentPrice) {
        // 배치가 도는 사이 사용자가 찜을 취소했거나 목표가를 바꿨을 수 있으므로, 최신 상태를 다시 조회
        Watchlist watchlist = watchlistRepository.findById(watchlistId).orElse(null);
        if (watchlist == null) {
            return; // 그 사이 삭제된 찜은 건너뜀
        }

        // 이번에 확인한 가격을 기록 (찜 목록 화면에서 현재가로 보여줌)
        watchlist.updateCurrentPrice(currentPrice);

        boolean isNowBelowTarget = currentPrice <= watchlist.getTargetPrice();

        if (isNowBelowTarget && !watchlist.getIsBelowTarget()) {
            // 방금 목표가 이하로 떨어짐 -> 알림 발송
            // isNowBelowTarget = true (현재 가격이 목표가보다 싸다)
            // isBelowTarget = false (이전엔 목표가 이하가 아니었음)
            notificationService.saveNotification(watchlist.getUser(), watchlist.getGame(), currentPrice);
            watchlist.markBelowTarget();
        } else if (!isNowBelowTarget && watchlist.getIsBelowTarget()) {
            // 다시 목표가 위로 올라감 -> 상태만 초기화 (알림은 안 보냄)
            // isNowBelowTarget = false (현재가가 목표가보다 비싸다)
            // isBelowTarget = true (이전엔 목표가 이하였음, 즉 할인이 끝남)
            watchlist.markAboveTarget();
        }
    }
}
