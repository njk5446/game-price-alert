package com.dymun.pricealert.user.service;

import com.dymun.pricealert.user.repository.UserRepository;
import com.dymun.pricealert.user.entity.User;
import com.dymun.pricealert.user.security.CustomUserDetails;
import com.dymun.pricealert.global.security.AuthenticatedUserLoader;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.CredentialsExpiredException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

// 로그인 시, 이메일로 사용자를 찾아 Spring Security가 쓸 수 있는 형태(UserDetails)로 변환
@Service
@RequiredArgsConstructor
public class CustomUserDetailsService implements UserDetailsService, AuthenticatedUserLoader {

    private final UserRepository userRepository;

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new UsernameNotFoundException("해당 이메일의 사용자를 찾을 수 없습니다: " + email));

        return new CustomUserDetails(user);
    }

    // JWT의 사용자 id로 사용자 조회 (JWT 필터가 global의 AuthenticatedUserLoader를 통해 호출)
    // 비밀번호를 바꾼 뒤에는, 바꾸기 전에 발급된 토큰을 거절함 (비밀번호가 유출돼 바꾼 경우, 이미 가진 토큰으로 계속 쓰지 못하게 하려고)
    @Override
    public CustomUserDetails loadUserById(Long userId, Instant tokenIssuedAt) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new UsernameNotFoundException("사용자를 찾을 수 없습니다: " + userId));

        LocalDateTime changedAt = user.getPasswordChangedAt();
        if (changedAt != null) {
            // JWT의 발급 시각은 초 단위라서 변경 시각도 초 단위로 맞춰 비교: 변경과 같은 초에 새로 로그인해서 받은 토큰이 거절되지 않게 함
            Instant changedAtSecond = changedAt.atZone(ZoneId.systemDefault()).toInstant().truncatedTo(ChronoUnit.SECONDS);
            if (tokenIssuedAt.isBefore(changedAtSecond)) {
                throw new CredentialsExpiredException("비밀번호를 바꾸기 전에 발급된 토큰입니다.");
            }
        }

        return new CustomUserDetails(user);
    }
}
