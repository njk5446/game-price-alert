package com.dymun.pricealert.user.controller;

import com.dymun.pricealert.user.service.UserService;
import com.dymun.pricealert.user.entity.User;
import com.dymun.pricealert.user.dto.DeleteAccountRequest;
import com.dymun.pricealert.user.dto.MeResponse;
import com.dymun.pricealert.user.security.CustomUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "User", description = "사용자 정보 API")
@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @Operation(summary = "내 정보 조회", description = "로그인한 사용자의 정보를 조회 (로그인하지 않았으면 401)")
    @GetMapping("/me")
    public MeResponse getMe(@AuthenticationPrincipal CustomUserDetails userDetails) {
        return userService.getMe(userDetails.getUserId());
    }

    @Operation(summary = "회원 탈퇴", description = "비밀번호를 확인한 뒤 계정과 찜, 알림 기록을 삭제 (되돌릴 수 없음)")
    @DeleteMapping("/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteMe(@AuthenticationPrincipal CustomUserDetails userDetails,
                         @Valid @RequestBody DeleteAccountRequest request) {
        userService.deleteAccount(userDetails.getUserId(), request.getPassword());
    }
}
