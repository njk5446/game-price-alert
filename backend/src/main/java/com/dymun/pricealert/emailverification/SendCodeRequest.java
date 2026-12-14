package com.dymun.pricealert.emailverification;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 인증번호 발송 요청 바디
// 이메일 검증 규칙은 SignUpRequest와 같게 유지: 인증은 통과했는데 가입에서 형식 오류가 나는 어긋남을 막기 위해서
@Getter
@NoArgsConstructor
public class SendCodeRequest {

    @NotBlank(message = "이메일을 입력해 주세요")
    @Email(message = "올바른 이메일 형식이 아닙니다")
    @Size(max = 255, message = "이메일은 255자 이하여야 합니다")
    private String email;
}
