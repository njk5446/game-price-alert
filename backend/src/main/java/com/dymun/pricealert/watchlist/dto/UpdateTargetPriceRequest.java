package com.dymun.pricealert.watchlist.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 목표가 수정 요청
@Getter
@NoArgsConstructor
public class UpdateTargetPriceRequest {

    @NotNull(message = "목표가를 입력해 주세요")
    @Positive(message = "목표가는 1 이상이어야 합니다")
    private Integer newTargetPrice;
}
