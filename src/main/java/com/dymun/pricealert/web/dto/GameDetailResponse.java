package com.dymun.pricealert.web.dto;

import com.dymun.pricealert.external.itad.dto.ItadHistoryResult;
import com.dymun.pricealert.external.itad.dto.ItadPriceResult;
import com.dymun.pricealert.game.GameDetail;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.List;

// 게임 상세 화면 응답 - 현재가, 역대 최저가, 가격 추이를 한 번에 내려줌
@Getter
@RequiredArgsConstructor
public class GameDetailResponse {
    private final String title; // 게임 제목
    private final String boxart; // 카드/목록용 이미지
    private final Integer currentPrice; // 현재 가격
    private final Integer discountRate; // 할인율(%) (할인 없으면 0, 게임 자체가 없으면 null)
    private final String saleEndsAt; // 할인 종료 시점 (할인 없으면 null)
    private final String flag; // 할인 배지 - N: 새 역대 최저가, H: 역대 최저가, S: 스토어 최저가 (없으면 null)
    private final ItadPriceResult.HistoryLow historyLow; // 역대 최저가 (전체/1년/3개월)
    private final List<ItadHistoryResult> priceHistory; // 최근 3개월 가격 변동 이력

    // 서비스가 만든 상세조회 결과를 화면 응답으로 변환
    public static GameDetailResponse from(GameDetail detail) {
        return new GameDetailResponse(
                detail.getTitle(),
                detail.getBoxart(),
                detail.getCurrentPrice(),
                detail.getDiscountRate(),
                detail.getSaleEndsAt(),
                detail.getFlag(),
                detail.getHistoryLow(),
                detail.getPriceHistory()
        );
    }
}
