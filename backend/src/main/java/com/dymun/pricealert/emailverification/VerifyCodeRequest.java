package com.dymun.pricealert.emailverification;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 인증번호 확인 요청 바디
@Getter
@NoArgsConstructor
public class VerifyCodeRequest {

    @NotBlank(message = "이메일을 입력해 주세요")
    @Email(message = "올바른 이메일 형식이 아닙니다")
    @Size(max = 255, message = "이메일은 255자 이하여야 합니다")
    private String email;

    // 숫자 6자리만 허용: 형식이 틀린 입력은 DB를 조회하기 전에 걸러내고, 틀린 횟수에도 세지 않음
    @NotBlank(message = "인증번호를 입력해 주세요")
    @Pattern(regexp = "^\\d{6}$", message = "인증번호는 숫자 6자리입니다")
    private String code;
}
