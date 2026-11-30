package com.dymun.pricealert.web.dto;

import com.dymun.pricealert.game.GameDeals;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.ArrayList;
import java.util.List;

// 게임 목록 응답 DTO - 게임 목록 + 다음 페이지 정보
@Getter
@RequiredArgsConstructor
public class GameListResponse {

    private final List<GameListItem> games; // 현재 페이지의 게임 목록
    private final Integer nextOffset; // 다음 페이지 요청 시 쓸 offset
    private final Boolean hasMore; // 다음 페이지가 더 있는지 여부

    // 서비스가 만든 목록 조회 결과를 화면 응답으로 변환
    public static GameListResponse from(GameDeals deals) {
        List<GameListItem> items = new ArrayList<>();
        for (GameDeals.Item item : deals.getGames()) {
            items.add(GameListItem.from(item));
        }
        return new GameListResponse(items, deals.getNextOffset(), deals.getHasMore());
    }

    // 목록 화면에 보여줄 게임 한 건의 정보
    @Getter
    @RequiredArgsConstructor
    public static class GameListItem {
        private final String itadId; // ITAD 게임 ID
        private final String title; // 게임 제목
        private final String boxart; // 카드용 이미지
        private final Integer currentPrice; // 할인 적용된 현재 가격
        private final Integer discountRate; // 할인율(%)
        private final String flag; // 할인 배지 - N/H/S (없으면 null)

        // 서비스 결과의 게임 한 건을 화면 응답 항목으로 변환
        public static GameListItem from(GameDeals.Item item) {
            return new GameListItem(
                    item.getItadId(),
                    item.getTitle(),
                    item.getBoxart(),
                    item.getCurrentPrice(),
                    item.getDiscountRate(),
                    item.getFlag()
            );
        }
    }
}
