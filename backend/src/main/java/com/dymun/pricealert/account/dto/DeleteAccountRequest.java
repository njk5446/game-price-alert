package com.dymun.pricealert.account.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 회원 탈퇴 요청 바디: 로그인 토큰이 탈취되어도 계정이 지워지지 않게 비밀번호를 다시 확인함
@Getter
@NoArgsConstructor
public class DeleteAccountRequest {

    @NotBlank(message = "비밀번호를 입력해 주세요")
    private String password;
}
