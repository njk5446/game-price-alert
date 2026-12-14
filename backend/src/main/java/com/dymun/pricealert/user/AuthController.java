package com.dymun.pricealert.user;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// 회원가입/로그인 API
@Tag(name = "Auth", description = "회원가입/로그인 API")
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final UserService userService;

    @Operation(summary = "회원가입", description = "이메일과 비밀번호로 회원가입합니다.")
    @PostMapping("/signup")
    public void signUp(@Valid @RequestBody SignUpRequest req) {
        userService.signUp(req.getEmail(), req.getPassword());
    }

    // 이메일이 URL(쿼리)에 남으면 서버 접근 로그에 기록되므로 GET이 아닌 POST 바디로 받음
    @Operation(summary = "이메일 중복 확인", description = "가입에 사용할 수 있는 이메일인지 확인합니다.")
    @PostMapping("/check-email")
    public CheckEmailResponse checkEmail(@Valid @RequestBody CheckEmailRequest req) {
        return new CheckEmailResponse(userService.isEmailAvailable(req.getEmail()));
    }

    @Operation(summary = "로그인", description = "이메일과 비밀번호로 로그인하고 JWT를 발급받습니다.")
    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest req) {
        return new LoginResponse(userService.login(req.getEmail(), req.getPassword()));
    }

}
