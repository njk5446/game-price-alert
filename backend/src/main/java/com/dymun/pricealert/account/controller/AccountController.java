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

@Tag(name = "Account", description = "계정 API")
@RestController
@RequestMapping("/api/account")
@RequiredArgsConstructor
public class AccountController {

    private final AccountService accountService;

    @Operation(summary = "회원 탈퇴", description = "비밀번호를 확인한 뒤 계정과 찜, 알림 기록을 삭제 (되돌릴 수 없음)")
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAccount(@AuthenticationPrincipal CustomUserDetails userDetails,
                              @Valid @RequestBody DeleteAccountRequest request) {
        accountService.deleteAccount(userDetails.getUserId(), request.getPassword());
    }
}
