package com.dymun.pricealert.auth.dto;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

// 재설정 인증번호 확인 응답: 이메일 인증을 마친 사람에게만 주는 일회용 증표
@Getter
@RequiredArgsConstructor
public class ResetTokenResponse {
    private final String resetToken; // 비밀번호 재설정 요청에 함께 보내야 하는 토큰
}
