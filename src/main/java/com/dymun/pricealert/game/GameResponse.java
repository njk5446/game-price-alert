package com.dymun.pricealert.game;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

// 게임 등록 응답 - 등록된(또는 이미 등록돼 있던) 게임 한 건. 엔티티를 그대로 내보내지 않고 화면에 필요한 값만 담음
@Getter
@RequiredArgsConstructor
public class GameResponse {
    private final Long gameId; // 게임 상세조회, 찜하기에 사용 (DB 번호)
    private final String itadId; // ITAD 게임 ID
    private final String title; // 게임 제목
    private final String boxart; // 카드/목록용 이미지

    // 게임 엔티티를 화면 응답으로 변환
    public static GameResponse from(Game game) {
        return new GameResponse(
                game.getId(),
                game.getItadId().toString(),
                game.getTitle(),
                game.getBoxArtUrl()
        );
    }
}
