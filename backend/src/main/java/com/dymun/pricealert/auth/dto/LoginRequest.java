package com.dymun.pricealert.auth.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 로그인 요청 바디
// 형식/길이는 검사하지 않고 입력 여부만 확인: 기존 가입자(정책 변경 전 비밀번호)가 로그인할 수 있어야 하고, 비밀번호 정책을 로그인 오류로 드러내지 않기 위해서
@Getter
@NoArgsConstructor
public class LoginRequest {

    @NotBlank(message = "이메일을 입력해 주세요")
    private String email;

    @NotBlank(message = "비밀번호를 입력해 주세요")
    private String password;
}
