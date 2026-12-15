package com.dymun.pricealert.user.service;

import com.dymun.pricealert.user.repository.UserRepository;
import com.dymun.pricealert.user.entity.User;
import com.dymun.pricealert.user.security.CustomUserDetails;
import com.dymun.pricealert.global.security.AuthenticatedUserLoader;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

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
    @Override
    public CustomUserDetails loadUserById(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new UsernameNotFoundException("사용자를 찾을 수 없습니다: " + userId));

        return new CustomUserDetails(user);
    }
}
