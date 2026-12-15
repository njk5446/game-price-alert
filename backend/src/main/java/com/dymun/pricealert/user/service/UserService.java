package com.dymun.pricealert.user.service;

import com.dymun.pricealert.global.exception.NotFoundException;
import com.dymun.pricealert.user.dto.MeResponse;
import com.dymun.pricealert.user.entity.User;
import com.dymun.pricealert.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 사용자 정보 조회를 맡음. 가입과 로그인은 auth, 회원 탈퇴는 account가 맡음
@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;

    // 내 정보 조회 (읽기 전용)
    @Transactional(readOnly = true)
    public MeResponse getMe(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("사용자를 찾을 수 없습니다."));
        return MeResponse.from(user);
    }
}
