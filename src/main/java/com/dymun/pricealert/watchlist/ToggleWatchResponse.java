package com.dymun.pricealert.watchlist;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

// 찜하기/찜취소 토글 응답 - 토글 후 현재 상태를 알려줌
@Getter
@RequiredArgsConstructor
public class ToggleWatchResponse {
    private final Boolean watched; // true: 새로 찜함, false: 찜을 취소함
    private final Long watchlistId; // 찜한 경우 목표가 수정 API에 사용 (취소했으면 null)
}
