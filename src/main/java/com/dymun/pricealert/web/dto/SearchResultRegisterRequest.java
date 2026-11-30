package com.dymun.pricealert.web.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;

// 검색 결과로 게임 등록 요청 (사용자가 자동완성에서 선택한 게임)
// 게임 ID만 받고, 제목/이미지는 서버가 ITAD에서 직접 조회 (클라이언트가 보낸 값은 믿지 않음)
@Getter
@NoArgsConstructor
public class SearchResultRegisterRequest {
    private String itadId;
}
