package com.dymun.pricealert.game;

import com.dymun.pricealert.external.itad.dto.ItadDealsResponse;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.List;

// 할인 중인 게임 목록 조회 결과 - 서비스가 반환하는 도메인 쪽 결과 객체 (화면 응답 형태는 web 쪽 GameListResponse가 따로 만든다)
@Getter
@RequiredArgsConstructor
public class GameDeals {

    private final List<Item> games; // 현재 페이지의 게임 목록
    private final Integer nextOffset; // 다음 페이지 요청 시 쓸 offset
    private final Boolean hasMore; // 다음 페이지가 더 있는지 여부

    // 목록에 보여줄 게임 한 건의 정보
    @Getter
    @RequiredArgsConstructor
    public static class Item {
        private final String itadId; // ITAD 게임 ID
        private final String title; // 게임 제목
        private final String boxart; // 카드용 이미지
        private final Integer currentPrice; // 할인 적용된 현재 가격
        private final Integer discountRate; // 할인율(%)
        private final String flag; // 할인 배지 - N/H/S (없으면 null)

        // ITAD 응답 한 건을 Item으로 변환
        public static Item from(ItadDealsResponse.ItadDealsResult result) {
            ItadDealsResponse.Deal deal = result.getDeal();
            return new Item(
                    result.getId(),
                    result.getTitle(),
                    result.getAssets().getBoxart(),
                    deal.getPrice().getAmountInt(),
                    deal.getCut(),
                    deal.getFlag()
            );
        }
    }
}
