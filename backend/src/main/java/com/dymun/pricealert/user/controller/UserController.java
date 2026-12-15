package com.dymun.pricealert.user.controller;

import com.dymun.pricealert.user.service.UserService;
import com.dymun.pricealert.user.dto.MeResponse;
import com.dymun.pricealert.user.security.CustomUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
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
}
