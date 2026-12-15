package com.dymun.pricealert.account.controller;

import com.dymun.pricealert.account.dto.DeleteAccountRequest;
import com.dymun.pricealert.account.service.AccountService;
import com.dymun.pricealert.user.security.CustomUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

// 주소는 사용자 리소스(/api/users/me) 그대로 유지: 프론트와의 약속(API)은 바꾸지 않고 내부 구조만 나눔
@Tag(name = "User", description = "사용자 정보 API")
@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class AccountController {

    private final AccountService accountService;

    @Operation(summary = "회원 탈퇴", description = "비밀번호를 확인한 뒤 계정과 찜, 알림 기록을 삭제 (되돌릴 수 없음)")
    @DeleteMapping("/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteMe(@AuthenticationPrincipal CustomUserDetails userDetails,
                         @Valid @RequestBody DeleteAccountRequest request) {
        accountService.deleteAccount(userDetails.getUserId(), request.getPassword());
    }
}
