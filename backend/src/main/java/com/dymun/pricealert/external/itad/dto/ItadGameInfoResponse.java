package com.dymun.pricealert.external.itad.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.annotation.JsonDeserialize;

// ITAD 게임 정보(info) API 응답 - itadId로 게임의 기본 정보를 조회할 때 사용 (찜하기, 상세조회에서 서버가 직접 확인)
// 최상위에 바로 id/title/assets가 온다. 쓰는 필드만 선언
@Getter
@NoArgsConstructor
public class ItadGameInfoResponse {

    private String id; // ITAD 게임 ID (UUID)
    private String title; // 게임 제목 (영어)
    private String type; // game/dlc/package 등 - 등록 시 "game"만 허용
    @JsonDeserialize(using = AssetsDeserializer.class)
    private Assets assets; // 이미지 정보 (비어 있을 수 있어 사용 전 null 체크 필요)

    // ITAD 상세 API가 이미지 정보 대신 빈 배열을 보내는 경우만 예외로 허용한다.
    public static class AssetsDeserializer extends ValueDeserializer<Assets> {
        @Override
        public Assets deserialize(JsonParser parser, DeserializationContext context) {
            if (parser.currentToken() != JsonToken.START_ARRAY) {
                return context.readValue(parser, Assets.class);
            }
            if (parser.nextToken() == JsonToken.END_ARRAY) {
                return null;
            }
            return context.reportInputMismatch(Assets.class, "Expected an assets object or an empty array");
        }
    }

    // 게임 이미지 주소
    @Getter
    @NoArgsConstructor
    public static class Assets {
        private String boxart; // 박스아트 (목록/카드용 이미지)
        private String banner400; // 배너 (상세 화면용 이미지)
    }
}
