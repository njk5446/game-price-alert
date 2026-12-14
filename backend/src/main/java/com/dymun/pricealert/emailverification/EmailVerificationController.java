package com.dymun.pricealert.emailverification;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// 회원가입 전 이메일 인증 API
// /api/auth/** 아래라서 로그인 없이 호출할 수 있음 (SecurityConfig 변경 불필요)
@Tag(name = "EmailVerification", description = "회원가입 전 이메일 인증 API")
@RestController
@RequestMapping("/api/auth/email-verifications")
@RequiredArgsConstructor
public class EmailVerificationController {

    private final EmailVerificationService emailVerificationService;

    // 이메일을 URL이 아닌 POST 바디로 받음: URL에 남으면 서버 접근 로그에 기록되기 때문
    @Operation(summary = "인증번호 발송", description = "이메일로 6자리 인증번호를 보냅니다. 이미 가입된 이메일이면 보내지 않습니다.")
    @PostMapping
    public void sendCode(@Valid @RequestBody SendCodeRequest req) {
        emailVerificationService.sendCode(req.getEmail());
    }

    @Operation(summary = "인증번호 확인", description = "받은 인증번호가 맞는지 확인하고, 맞으면 이메일 인증을 완료합니다.")
    @PostMapping("/verify")
    public void verifyCode(@Valid @RequestBody VerifyCodeRequest req) {
        emailVerificationService.verifyCode(req.getEmail(), req.getCode());
    }
}
