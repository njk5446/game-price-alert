package com.dymun.pricealert.pricecheck.service;

import com.dymun.pricealert.watchlist.entity.Watchlist;
import com.dymun.pricealert.watchlist.repository.WatchlistRepository;
import com.dymun.pricealert.external.itad.ItadClient;
import com.dymun.pricealert.external.itad.dto.ItadPriceResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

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
            return;
        }

        // 2. 찜한 게임들의 itad_id를 중복 없이 모으기
        List<String> itadIds = new ArrayList<>();
        for (Watchlist watchlist : allWatchlists) {
            String itadId = watchlist.getGame().getItadId().toString();
            if (!itadIds.contains(itadId)) {
                itadIds.add(itadId);
            }
        }

        // 3. ITAD에 한번에 가격 물어보기
        List<ItadPriceResponse> priceResults = itadClient.prices(itadIds);

        // 4. 찜 목록을 하나씩 다 조회하고, 가격을 확인하고 처리 (한 건이 실패해도 나머지는 계속 처리)
        int successCount = 0;
        int failCount = 0;
        for (Watchlist watchlist : allWatchlists) {
            String itadId = watchlist.getGame().getItadId().toString();

            // 4-1. priceResults 중에서, 이 게임에 해당하는 결과 찾기
            ItadPriceResponse matchedResult = findMatchingResult(priceResults, itadId);
            if (matchedResult == null) {
                continue; // 못 찾으면 이 watchlist는 건너뜀
            }

            // 4-2. 그 결과에서 스팀 가격만 꺼내기
            ItadPriceResponse.Deal steamDeal = matchedResult.getSteamDeal();
            if (steamDeal == null) {
                continue; // 스팀 가격이 없으면 건너뜀
            }
            Integer steamPrice = steamDeal.getPrice().getAmountInt();
            Integer steamRegular = steamDeal.getRegular() != null ? steamDeal.getRegular().getAmountInt() : null;

            // 4-3. 찜 한 건 처리 (이 호출 안에서만 트랜잭션이 걸림)
            // 실패하면 그 건만 롤백되므로, 로그만 남기고 다음 건으로 넘어감 (다음 배치 때 다시 시도됨)
            try {
                priceCheckProcessor.process(watchlist.getId(), steamPrice, steamRegular, steamDeal.getUrl());
                successCount++;
            } catch (Exception e) {
                failCount++;
                log.error("가격 처리 실패 - watchlistId={}, itadId={}", watchlist.getId(), itadId, e);
            }
        }

        // 5. 결과 요약: 일부만 실패했는지, 전부 실패했는지(공통 장애) 한눈에 구분하기 위함
        log.info("가격 체크 완료 - 전체 {}건, 성공 {}건, 실패 {}건", allWatchlists.size(), successCount, failCount);
    }

    // priceResults 중에서 itadId가 일치하는 것을 찾는 메서드
    private ItadPriceResponse findMatchingResult(List<ItadPriceResponse> priceResults, String itadId) {
        for (ItadPriceResponse result : priceResults) {
            if (result.getId().equals(itadId)) {
                return result;
            }
        }
        return null;
    }
}
