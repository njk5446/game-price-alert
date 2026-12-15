package com.dymun.pricealert.watchlist.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 찜하기 요청
@Getter
@NoArgsConstructor
public class AddWatchRequest {

    // UUID 형식 검사는 서비스(GameService.parseItadId)가 하므로 여기서는 입력 여부만 확인
    @NotBlank(message = "게임 ID를 입력해 주세요")
    private String itadId; // ITAD 게임 ID (검색 결과에서 선택한 게임)

    @NotNull(message = "목표가를 입력해 주세요")
    @Positive(message = "목표가는 1 이상이어야 합니다")
    private Integer targetPrice;
}
