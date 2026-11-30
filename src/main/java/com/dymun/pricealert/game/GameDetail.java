package com.dymun.pricealert.game;

import com.dymun.pricealert.external.itad.dto.ItadHistoryResult;
import com.dymun.pricealert.external.itad.dto.ItadPriceResult;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.List;

// 게임 상세조회 결과 - 서비스가 반환하는 도메인 쪽 결과 객체 (화면 응답 형태는 web 쪽 GameDetailResponse가 따로 만든다)
@Getter
@RequiredArgsConstructor
public class GameDetail {
    private final String title; // 게임 제목
    private final String boxart; // 카드/목록용 이미지
    private final Integer currentPrice; // 현재 가격
    private final Integer discountRate; // 할인율(%) (스팀 가격 정보가 없으면 null)
    private final String saleEndsAt; // 할인 종료 시점 (할인 없으면 null)
    private final String flag; // 할인 배지 - N/H/S (없으면 null)
    private final ItadPriceResult.HistoryLow historyLow; // 역대 최저가 (전체/1년/3개월)
    private final List<ItadHistoryResult> priceHistory; // 최근 3개월 가격 변동 이력
}
