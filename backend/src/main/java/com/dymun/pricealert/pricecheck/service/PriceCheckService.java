package com.dymun.pricealert.pricecheck.service;

import com.dymun.pricealert.watchlist.entity.Watchlist;
import com.dymun.pricealert.watchlist.repository.WatchlistRepository;
import com.dymun.pricealert.external.itad.ItadClient;
import com.dymun.pricealert.external.itad.dto.ItadPriceResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

// 가격 확인 배치 로직: 찜한 게임들의 가격을 확인해서 목표가 도달 시 알림 발송
@Slf4j
@Service
@RequiredArgsConstructor
public class PriceCheckService {

    private final WatchlistRepository watchlistRepository;
    private final ItadClient itadClient;
    private final PriceCheckProcessor priceCheckProcessor;

    // 전체에는 트랜잭션을 걸지 않음: ITAD 호출 동안 DB 연결을 잡고 있지 않고, 찜 한 건씩 별도 트랜잭션(PriceCheckProcessor)으로 처리
    public void checkPrices() {
        // 1. 전체 찜 목록 가져오기
        List<Watchlist> allWatchlists = watchlistRepository.findAllWithGameAndUser();

        if (allWatchlists.isEmpty()) {
            log.info("가격 체크 완료 - 전체 0건");
            return;
        }

        // 2. 처음 등장한 순서를 유지하면서 게임 ID 중복 제거
        Set<String> itadIds = new LinkedHashSet<>();
        for (Watchlist watchlist : allWatchlists) {
            itadIds.add(watchlist.getGame().getItadId().toString());
        }

        // 3. 같은 ID가 여러 번 응답되면 기존처럼 첫 번째 결과를 사용
        Map<String, ItadPriceResponse> pricesById = new HashMap<>();
        for (ItadPriceResponse result : itadClient.pricesForBatch(new ArrayList<>(itadIds))) {
            pricesById.putIfAbsent(result.getId(), result);
        }

        // 4. 찜 목록을 하나씩 다 조회하고, 가격을 확인하고 처리 (한 건이 실패해도 나머지는 계속 처리)
        int successCount = 0;
        int failCount = 0;
        int missingResponseCount = 0;
        int missingSteamPriceCount = 0;
        int deletedCount = 0;
        for (Watchlist watchlist : allWatchlists) {
            String itadId = watchlist.getGame().getItadId().toString();

            // 4-1. 게임 ID로 가격 조회
            ItadPriceResponse matchedResult = pricesById.get(itadId);
            if (matchedResult == null) {
                missingResponseCount++;
                continue;
            }

            // 4-2. 그 결과에서 스팀 가격만 꺼내기
            ItadPriceResponse.Deal steamDeal = matchedResult.getSteamDeal();
            if (steamDeal == null || steamDeal.getPrice().getAmountInt() == null) {
                missingSteamPriceCount++;
                continue;
            }
            Integer steamPrice = steamDeal.getPrice().getAmountInt();
            Integer steamRegular = steamDeal.getRegular() != null ? steamDeal.getRegular().getAmountInt() : null;

            // 4-3. 찜 한 건 처리 (이 호출 안에서만 트랜잭션이 걸림)
            // 실패하면 그 건만 롤백되므로, 로그만 남기고 다음 건으로 넘어감 (다음 배치 때 다시 시도됨)
            try {
                if (priceCheckProcessor.process(watchlist.getId(), steamPrice, steamRegular, steamDeal.getUrl())) {
                    successCount++;
                } else {
                    deletedCount++;
                }
            } catch (Exception e) {
                failCount++;
                log.error("가격 처리 실패 - watchlistId={}, itadId={}", watchlist.getId(), itadId, e);
            }
        }

        // 5. 동일 게임을 여러 명이 찜한 경우에도 찜 한 건마다 집계한다.
        log.info("가격 체크 완료 - 전체 {}건, 성공 {}건, 처리 실패 {}건, 가격 응답 없음 {}건, Steam 가격 없음 {}건, 삭제된 찜 {}건",
                allWatchlists.size(), successCount, failCount, missingResponseCount, missingSteamPriceCount, deletedCount);
    }

}
