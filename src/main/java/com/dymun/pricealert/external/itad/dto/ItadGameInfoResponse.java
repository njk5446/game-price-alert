package com.dymun.pricealert.external.itad.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;

// ITAD 게임 정보(info) API 응답 - itadId로 게임의 기본 정보를 조회할 때 사용 (검색 경로 등록 시 서버가 직접 확인)
// lookup 응답과 달리 game 객체로 감싸지 않고, 최상위에 바로 id/title/assets가 온다. 쓰는 필드만 선언
@Getter
@NoArgsConstructor
public class ItadGameInfoResponse {

    private String id; // ITAD 게임 ID (UUID)
    private String title; // 게임 제목 (영어)
    private String type; // game/dlc/package 등 - 등록 시 "game"만 허용
    private Assets assets; // 이미지 정보 (비어 있을 수 있어 사용 전 null 체크 필요)

    // 게임 이미지 주소
    @Getter
    @NoArgsConstructor
    public static class Assets {
        private String boxart; // 박스아트 (목록/카드용 이미지)
        private String banner400; // 배너 (상세 화면용 이미지)
    }
}
