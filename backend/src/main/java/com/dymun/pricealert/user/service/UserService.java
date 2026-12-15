package com.dymun.pricealert.user.service;

import com.dymun.pricealert.user.repository.UserRepository;
import com.dymun.pricealert.user.entity.User;
import com.dymun.pricealert.user.dto.MeResponse;
import com.dymun.pricealert.global.exception.BadRequestException;
import com.dymun.pricealert.global.exception.NotFoundException;
import com.dymun.pricealert.notification.repository.NotificationRepository;
import com.dymun.pricealert.watchlist.repository.WatchlistRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 사용자 정보(내 정보 조회, 회원 탈퇴)를 맡음. 가입과 로그인은 auth 패키지의 AuthService가 맡음
@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final WatchlistRepository watchlistRepository;
    private final NotificationRepository notificationRepository;

    // 내 정보 조회 (읽기 전용)
    @Transactional(readOnly = true)
    public MeResponse getMe(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("사용자를 찾을 수 없습니다."));
        return MeResponse.from(user);
    }

    // 회원 탈퇴(물리 삭제): 비밀번호 확인 → 알림 기록 → 찜 → 사용자 순으로 삭제
    // 찜과 알림이 사용자를 가리키는 외래 키라 사용자를 먼저 지우면 막히므로 자식부터 지우고, 하나라도 실패하면 모두 되돌리도록 한 트랜잭션으로 묶음
    // 비밀번호 불일치는 401이 아니라 400: 401은 프론트가 "로그인이 풀렸다"로 해석해 로그인 화면으로 보내기 때문
    @Transactional
    public void deleteAccount(Long userId, String rawPassword) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("사용자를 찾을 수 없습니다."));

        if (!passwordEncoder.matches(rawPassword, user.getPassword())) {
            throw new BadRequestException("비밀번호가 일치하지 않습니다.");
        }

        notificationRepository.deleteByUserId(userId);
        watchlistRepository.deleteByUserId(userId);
        userRepository.delete(user);
    }
}
