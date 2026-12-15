package com.dymun.pricealert.user.dto;

import com.dymun.pricealert.user.entity.User;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

// 내 정보 응답 - 화면에 필요한 값만 담음 (비밀번호 등 엔티티 내부는 내보내지 않음)
@Getter
@RequiredArgsConstructor
public class MeResponse {
    private final String email; // 로그인한 사용자의 이메일

    public static MeResponse from(User user) {
        return new MeResponse(user.getEmail());
    }
}
