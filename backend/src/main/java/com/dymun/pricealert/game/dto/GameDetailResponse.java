package com.dymun.pricealert.game.dto;

import com.dymun.pricealert.external.itad.dto.ItadHistoryResponse;
import com.dymun.pricealert.external.itad.dto.ItadPriceResponse;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.time.OffsetDateTime;
import java.util.List;

// 게임 상세 화면 응답 - 현재가, 역대 최저가, 가격 추이를 한 번에 내려줌
// ITAD 응답 클래스를 그대로 내보내지 않고, 화면에 필요한 값만 우리 형태로 담음 (가격 값은 ITAD 값 그대로)
@Getter
@RequiredArgsConstructor
public class GameDetailResponse {
    private final String itadId; // ITAD 게임 ID (이 게임을 찜할 때 사용)
    private final String title; // 게임 제목
    private final String boxart; // 카드/목록용 이미지
    private final String banner; // 상세 화면용 가로 이미지 (없으면 null)
    private final Integer currentPrice; // 현재 가격
    private final Integer discountRate; // 할인율(%) (할인 없으면 0, 게임 자체가 없으면 null)
    private final String saleEndsAt; // 할인 종료 시점 (할인 없으면 null)
    private final String flag; // 할인 배지 - N: 새 역대 최저가, H: 역대 최저가, S: 스토어 최저가 (없으면 null)
    private final String storeUrl; // 스토어 구매 링크 (ITAD 링크 그대로, 스팀에서 팔지 않으면 null)
    private final HistoryLow historyLow; // 역대 최저가 (전체/1년/3개월)
    private final List<PriceHistoryItem> priceHistory; // 최근 3개월 가격 변동 이력

    // 역대 최저가 - 기간별 가격 (정보가 없으면 null)
    @Getter
    @RequiredArgsConstructor
    public static class HistoryLow {
        private final Integer all; // 전체 기간 최저가
        private final Integer year1; // 최근 1년 최저가
        private final Integer month3; // 최근 3개월 최저가

        // ITAD 역대 최저가를 화면 응답으로 변환 (정보 자체가 없으면 null)
        public static HistoryLow from(ItadPriceResponse.HistoryLow historyLow) {
            if (historyLow == null) {
                return null;
            }
            return new HistoryLow(
                    amountOf(historyLow.getAll()),
                    amountOf(historyLow.getY1()),
                    amountOf(historyLow.getM3())
            );
        }

        private static Integer amountOf(ItadPriceResponse.Price price) {
            return price != null ? price.getAmountInt() : null;
        }
    }

    // 가격이 바뀐 시점 하나 - 이 목록을 시간순으로 이으면 가격 추이 그래프가 됨
    @Getter
    @RequiredArgsConstructor
    public static class PriceHistoryItem {
        private final OffsetDateTime changedAt; // 가격이 이 값으로 바뀐 시점
        private final Integer price; // 그 시점의 판매가 (할인 중이면 할인가)
        private final Integer regularPrice; // 그 시점의 정가
        private final Integer discountRate; // 그 시점의 할인율(%)

        // ITAD 가격 이력 한 건을 화면 응답으로 변환
        public static PriceHistoryItem from(ItadHistoryResponse history) {
            ItadHistoryResponse.Deal deal = history.getDeal();
            if (deal == null) {
                return new PriceHistoryItem(history.getTimestamp(), null, null, null);
            }
            return new PriceHistoryItem(
                    history.getTimestamp(),
                    amountOf(deal.getPrice()),
                    amountOf(deal.getRegular()),
                    deal.getCut()
            );
        }

        private static Integer amountOf(ItadHistoryResponse.Price price) {
            return price != null ? price.getAmountInt() : null;
        }
    }
}
