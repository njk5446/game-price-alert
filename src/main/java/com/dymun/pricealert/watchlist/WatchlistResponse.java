package com.dymun.pricealert.watchlist;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

// 내 찜 목록 한 건의 응답 - 화면에 필요한 값만 담음 (사용자 정보 등 엔티티 내부는 내보내지 않음)
@Getter
@RequiredArgsConstructor
public class WatchlistResponse {
    private final Long watchlistId; // 목표가 수정 API에 사용
    private final Long gameId; // 게임 상세조회 API에 사용
    private final String title; // 게임 제목
    private final String boxart; // 카드/목록용 이미지
    private final Integer targetPrice; // 내가 정한 목표가
    private final Integer currentPrice; // 배치가 마지막으로 확인한 스팀 현재가 (아직 확인 전이면 null)
    private final LocalDateTime lastCheckedAt; // 현재가를 마지막으로 확인한 시각 (아직 확인 전이면 null)
    private final Boolean isBelowTarget; // 목표가 이하로 내려가 알림을 보낸 상태인지

    // 찜 엔티티 목록을 화면 응답 목록으로 변환
    public static List<WatchlistResponse> fromList(List<Watchlist> watchlists) {
        List<WatchlistResponse> responses = new ArrayList<>();
        for (Watchlist watchlist : watchlists) {
            responses.add(from(watchlist));
        }
        return responses;
    }

    // 찜 엔티티 한 건을 화면 응답으로 변환
    public static WatchlistResponse from(Watchlist watchlist) {
        return new WatchlistResponse(
                watchlist.getId(),
                watchlist.getGame().getId(),
                watchlist.getGame().getTitle(),
                watchlist.getGame().getBoxArtUrl(),
                watchlist.getTargetPrice(),
                watchlist.getCurrentPrice(),
                watchlist.getLastCheckedAt(),
                watchlist.getIsBelowTarget()
        );
    }
}
