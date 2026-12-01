package com.dymun.pricealert.pricecheck;

import com.dymun.pricealert.watchlist.Watchlist;
import com.dymun.pricealert.watchlist.WatchlistRepository;
import com.dymun.pricealert.external.itad.ItadClient;
import com.dymun.pricealert.external.itad.dto.ItadPriceResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

// 가격 확인 배치 로직: 찜한 게임들의 가격을 확인해서 목표가 도달 시 알림 발송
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

        // 4. 찜 목록을 하나씩 다 조회하고, 가격을 확인하고 처리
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

            // 4-3. 찜 한 건 처리 (이 호출 안에서만 트랜잭션이 걸림)
            priceCheckProcessor.process(watchlist.getId(), steamPrice);
        }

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
