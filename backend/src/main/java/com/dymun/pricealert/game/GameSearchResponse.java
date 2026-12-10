package com.dymun.pricealert.game;

import com.dymun.pricealert.external.itad.dto.ItadSearchResponse;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

// 게임 검색(자동완성) 응답 - 검색 결과 한 건. ITAD 응답 클래스를 그대로 내보내지 않고 화면에 필요한 값만 담음
@Getter
@RequiredArgsConstructor
public class GameSearchResponse {
    private final String itadId; // ITAD 게임 ID (선택한 게임으로 등록할 때 사용)
    private final String title; // 게임 제목
    private final String boxart; // 카드/목록용 이미지 (이미지 정보가 없는 게임은 null)

    // ITAD 검색 결과 한 건을 화면 응답으로 변환
    public static GameSearchResponse from(ItadSearchResponse result) {
        String boxart = result.getAssets() != null ? result.getAssets().getBoxart() : null;
        return new GameSearchResponse(result.getId(), result.getTitle(), boxart);
    }
}
