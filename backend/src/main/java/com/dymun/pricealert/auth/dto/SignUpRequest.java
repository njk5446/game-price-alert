package com.dymun.pricealert.auth.dto;

import com.dymun.pricealert.global.validation.ValidEmail;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 회원가입 요청 바디
@Getter
@NoArgsConstructor
public class SignUpRequest {

    @ValidEmail
    private String email;

    @NotBlank(message = "이메일 인증이 필요합니다.")
    @Pattern(regexp = "^[0-9a-f]{64}$", message = "가입 인증 토큰 형식이 올바르지 않습니다.")
    private String signupToken;

    // 8~64자, 영문·숫자·특수문자를 각각 1개 이상 포함
    // 허용 문자를 공백 제외 ASCII로 제한: 64자 = 64바이트라서 BCrypt의 72바이트 한도를 넘어 뒷부분이 잘리는 일이 없음 (한글은 글자당 3바이트라 막아야 함)
    @NotBlank(message = "비밀번호를 입력해 주세요")
    @Size(min = 8, max = 64, message = "비밀번호는 8자 이상 64자 이하여야 합니다")
    @Pattern(
            regexp = "^(?=.*[A-Za-z])(?=.*\\d)(?=.*[^A-Za-z\\d])[\\x21-\\x7E]+$",
            message = "비밀번호는 영문, 숫자, 특수문자를 모두 포함해야 하며 한글과 공백은 사용할 수 없습니다"
    )
    private String password;
}
