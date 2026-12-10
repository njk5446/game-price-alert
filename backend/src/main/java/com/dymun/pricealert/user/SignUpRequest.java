package com.dymun.pricealert.user;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 회원가입 요청 바디
@Getter
@NoArgsConstructor
public class SignUpRequest {

    // 255자: users.email 컬럼의 기본 길이
    @NotBlank(message = "이메일을 입력해 주세요")
    @Email(message = "올바른 이메일 형식이 아닙니다")
    @Size(max = 255, message = "이메일은 255자 이하여야 합니다")
    private String email;

    // 8~20자: 일반적인 서비스의 비밀번호 길이 기준 (BCrypt가 처리하는 72바이트 한도보다 충분히 짧음)
    @NotBlank(message = "비밀번호를 입력해 주세요")
    @Size(min = 8, max = 20, message = "비밀번호는 8자 이상 20자 이하여야 합니다")
    private String password;
}
