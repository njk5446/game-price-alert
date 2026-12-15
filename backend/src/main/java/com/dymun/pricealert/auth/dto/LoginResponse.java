package com.dymun.pricealert.auth.dto;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

// 로그인 응답
@Getter
@RequiredArgsConstructor
public class LoginResponse {
    private final String accessToken; // 이후 요청의 Authorization 헤더에 담을 토큰
}