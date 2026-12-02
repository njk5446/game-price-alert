package com.dymun.pricealert.watchlist;

import lombok.Getter;
import lombok.NoArgsConstructor;

// 찜하기 요청
@Getter
@NoArgsConstructor
public class AddWatchRequest {
    private String itadId; // ITAD 게임 ID (검색 결과에서 선택한 게임)
    private Integer targetPrice;
}
