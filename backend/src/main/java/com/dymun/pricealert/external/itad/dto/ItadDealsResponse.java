package com.dymun.pricealert.external.itad.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.annotation.JsonDeserialize;

import java.util.List;

// ITAD 할인 목록(deals) API 응답 - 지금 할인 중인 게임들을 페이지 단위로 불러오기
@Getter
@NoArgsConstructor
public class ItadDealsResponse {

    private Integer nextOffset; // 다음 페이지를 요청할 때 쓸 offset
    private Boolean hasMore; // 다음 페이지가 더 있는지 여부
    private List<ItadDealsResult> list; // 현재 페이지의 게임 목록

    @Getter
    @NoArgsConstructor
    public static class ItadDealsResult {
        private String id; // ITAD 게임 id
        private String title; // 게임 제목
        private String type; // game, dlc, package 등 - 현재는 game만 걸러서 씀
        @JsonDeserialize(using = AssetsDeserializer.class)
        private Assets assets; // 이미지(박스아트, 배너) 정보 (비어 있을 수 있어 사용 전 null 체크 필요)
        private Deal deal; // 할인 정보
    }

    // 이미지 정보
    @Getter
    @NoArgsConstructor
    public static class Assets {
        private String boxart; // 카드/목록용 세로 이미지
        private String banner400; // 가로 배너 이미지
    }

    // ITAD가 빈 이미지 정보를 {} 대신 []로 보내는 경우만 null로 허용한다. 값이 든 배열은 그대로 실패시킨다.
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

    // 할인 정보
    @Getter
    @NoArgsConstructor
    public static class Deal {
        private Price price; // 할인 적용된 현재 가격
        private Price regular; // 할인 전 정가
        private Integer cut; // 할인율(%)
        private String flag; // 할인 배지 - N: 새 역대 최저가, H: 역대 최저가, S: 스토어 최저가 (없으면 null)
        private String expiry; // 할인 종료 시점
        private String url; // 스토어 구매 링크
    }

    @Getter
    @NoArgsConstructor
    public static class Price {
        private Integer amountInt; // 가격(정수, 소수점 없는 최소 단위)
        private String currency; // 통화 코드 (예: USD)
    }


}
