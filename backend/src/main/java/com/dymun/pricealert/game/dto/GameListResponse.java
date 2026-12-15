package com.dymun.pricealert.game.dto;

import com.dymun.pricealert.external.itad.dto.ItadDealsResponse;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.List;

// 게임 목록 응답 DTO - 게임 목록 + 다음 페이지 정보
@Getter
@RequiredArgsConstructor
public class GameListResponse {

    private final List<GameListItem> games; // 현재 페이지의 게임 목록
    private final Integer nextOffset; // 다음 페이지 요청 시 쓸 offset
    private final Boolean hasMore; // 다음 페이지가 더 있는지 여부

    // 목록 화면에 보여줄 게임 한 건의 정보
    @Getter
    @RequiredArgsConstructor
    public static class GameListItem {
        private final String itadId; // ITAD 게임 ID
        private final String title; // 게임 제목
        private final String boxart; // 카드용 이미지
        private final Integer currentPrice; // 할인 적용된 현재 가격
        private final Integer regularPrice; // 할인 전 정가 (화면에서 줄을 그어 현재가와 비교해 보여 줌)
        private final Integer discountRate; // 할인율(%)
        private final String flag; // 할인 배지 - N/H/S (없으면 null)

        // ITAD 응답 한 건을 GameListItem으로 변환 (이미지/할인 정보가 비어 있으면 해당 값은 null)
        public static GameListItem from(ItadDealsResponse.ItadDealsResult result) {
            String boxart = result.getAssets() != null ? result.getAssets().getBoxart() : null;

            ItadDealsResponse.Deal deal = result.getDeal();
            Integer currentPrice = null;
            Integer regularPrice = null;
            Integer discountRate = null;
            String flag = null;
            if (deal != null) {
                currentPrice = deal.getPrice() != null ? deal.getPrice().getAmountInt() : null;
                regularPrice = deal.getRegular() != null ? deal.getRegular().getAmountInt() : null;
                discountRate = deal.getCut();
                flag = deal.getFlag();
            }

            return new GameListItem(
                    result.getId(),
                    result.getTitle(),
                    boxart,
                    currentPrice,
                    regularPrice,
                    discountRate,
                    flag
            );
        }
    }
}
