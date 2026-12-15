package com.dymun.pricealert.auth.dto;

import com.dymun.pricealert.global.validation.ValidEmail;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 비밀번호 재설정 요청 바디: 인증번호 확인 때 받은 토큰과 새 비밀번호를 보냄
// 토큰이 필요한 이유: "이 이메일이 인증됐다"만 확인하면, 이메일 주소만 아는 사람이 주인이 인증을 끝낸 직후 먼저 재설정 요청을 보내 계정을 가로챌 수 있음
@Getter
@NoArgsConstructor
public class ResetPasswordRequest {

    @ValidEmail
    private String email;

    // 서버가 만든 64자리 16진수 토큰만 허용: 형식이 틀린 입력은 DB를 조회하기 전에 걸러냄
    @NotBlank(message = "인증 정보가 없습니다. 처음부터 다시 진행해 주세요")
    @Pattern(regexp = "^[0-9a-f]{64}$", message = "인증 정보가 올바르지 않습니다. 처음부터 다시 진행해 주세요")
    private String resetToken;

    // 회원가입과 같은 비밀번호 규칙 (SignUpRequest 참고)
    @NotBlank(message = "새 비밀번호를 입력해 주세요")
    @Size(min = 8, max = 64, message = "비밀번호는 8자 이상 64자 이하여야 합니다")
    @Pattern(
            regexp = "^(?=.*[A-Za-z])(?=.*\\d)(?=.*[^A-Za-z\\d])[\\x21-\\x7E]+$",
            message = "비밀번호는 영문, 숫자, 특수문자를 모두 포함해야 하며 한글과 공백은 사용할 수 없습니다"
    )
    private String newPassword;
}
