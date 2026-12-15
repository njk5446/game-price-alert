package com.dymun.pricealert.pricecheck.scheduler;

import com.dymun.pricealert.pricecheck.service.PriceCheckService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// 가격 확인 배치를 "언제" 실행할지 담당
// @Component로 빈 등록해야 스프링이 이 클래스의 @Scheduled 메서드를 찾을 수 있음
@Slf4j
@Component
@RequiredArgsConstructor
public class PriceCheckScheduler {

    private final PriceCheckService priceCheckService;

    // 실행 주기는 application.properties의 pricecheck.cron으로 정함 (환경마다 다르게 바꿀 수 있도록)
    @Scheduled(cron = "${pricecheck.cron}")
//    @Scheduled(cron = "*/30 * * * * *") // 매 10초마다 테스트용으로
    public void runPriceCheck() {
        log.info("가격 체크 배치 시작");
        try {
            priceCheckService.checkPrices();
        } catch (Exception e) {
            // ITAD 호출 실패, 찜 목록 조회 실패 등 배치 전체가 실패한 경우 - 이번 회차는 건너뛰고 다음 주기에 다시 시도
            log.error("가격 체크 배치 실패", e);
        }
    }
}
