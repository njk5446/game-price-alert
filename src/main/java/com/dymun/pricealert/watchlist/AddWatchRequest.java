package com.dymun.pricealert.watchlist;

import lombok.Getter;
import lombok.NoArgsConstructor;

// 찜하기 요청
@Getter
@NoArgsConstructor
public class AddWatchRequest {
    private Long gameId;
    private Integer targetPrice;
}
