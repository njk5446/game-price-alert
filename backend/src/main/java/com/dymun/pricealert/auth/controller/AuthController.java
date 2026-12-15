package com.dymun.pricealert.auth.controller;

import com.dymun.pricealert.auth.dto.LoginRequest;
import com.dymun.pricealert.auth.dto.LoginResponse;
import com.dymun.pricealert.auth.dto.ResetPasswordRequest;
import com.dymun.pricealert.auth.dto.ResetTokenResponse;
import com.dymun.pricealert.auth.dto.SignUpRequest;
import com.dymun.pricealert.auth.service.AuthService;
import com.dymun.pricealert.email.service.EmailVerificationService;
import com.dymun.pricealert.email.dto.SendCodeRequest;
import com.dymun.pricealert.email.dto.VerifyCodeRequest;
import com.dymun.pricealert.email.entity.VerificationPurpose;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// 인증 API: 가입 전 이메일 인증, 회원가입, 로그인, 비밀번호 재설정 (/api/auth/** 아래라서 로그인 없이 호출할 수 있음)
@Tag(name = "Auth", description = "이메일 인증/회원가입/로그인 API")
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final EmailVerificationService emailVerificationService; // 번호 확인은 사용자 정보가 필요 없어서 AuthService를 거치지 않고 바로 부름

    // 이메일을 URL이 아닌 POST 바디로 받음: URL에 남으면 서버 접근 로그에 기록되기 때문
    @Operation(summary = "인증번호 발송", description = "이메일로 6자리 인증번호를 보냅니다. 이미 가입된 이메일이면 보내지 않습니다.")
    @PostMapping("/send-code")
    public void sendCode(@Valid @RequestBody SendCodeRequest req) {
        authService.sendSignupCode(req.getEmail());
    }

    @Operation(summary = "인증번호 확인", description = "받은 인증번호가 맞는지 확인하고, 맞으면 이메일 인증을 완료합니다.")
    @PostMapping("/verify-code")
    public void verifyCode(@Valid @RequestBody VerifyCodeRequest req) {
        emailVerificationService.verifyCode(req.getEmail(), req.getCode(), VerificationPurpose.SIGNUP);
    }

    @Operation(summary = "회원가입", description = "이메일과 비밀번호로 회원가입합니다.")
    @PostMapping("/signup")
    public void signUp(@Valid @RequestBody SignUpRequest req) {
        authService.signUp(req.getEmail(), req.getPassword());
    }

    // 가입된 이메일인지 알려 주지 않기 위해 어떤 이메일이든 같은 성공 응답을 줌
    @Operation(summary = "재설정 인증번호 발송", description = "가입된 이메일이면 6자리 인증번호를 보냅니다. 가입 여부와 관계없이 같은 응답을 줍니다.")
    @PostMapping("/password-reset/send-code")
    public void sendPasswordResetCode(@Valid @RequestBody SendCodeRequest req) {
        authService.sendPasswordResetCode(req.getEmail());
    }

    @Operation(summary = "재설정 인증번호 확인", description = "인증번호가 맞으면 비밀번호 재설정에 쓸 토큰을 돌려줍니다.")
    @PostMapping("/password-reset/verify-code")
    public ResetTokenResponse verifyPasswordResetCode(@Valid @RequestBody VerifyCodeRequest req) {
        return new ResetTokenResponse(authService.verifyPasswordResetCode(req.getEmail(), req.getCode()));
    }

    @Operation(summary = "비밀번호 재설정", description = "인증번호 확인 때 받은 토큰이 맞으면 새 비밀번호로 변경합니다.")
    @PostMapping("/password-reset")
    public void resetPassword(@Valid @RequestBody ResetPasswordRequest req) {
        authService.resetPassword(req.getEmail(), req.getResetToken(), req.getNewPassword());
    }

    @Operation(summary = "로그인", description = "이메일과 비밀번호로 로그인하고 JWT를 발급받습니다.")
    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest req) {
        return new LoginResponse(authService.login(req.getEmail(), req.getPassword()));
    }

}
