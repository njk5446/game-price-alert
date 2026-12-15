package com.dymun.pricealert.global.security;

import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

// JWT 필터가 "토큰의 사용자 id로 사용자를 불러오는 일"을 맡기는 창구
// 필터(global)가 user 패키지를 직접 알지 않도록, 필요한 기능만 이 인터페이스로 정의하고 user가 구현함 (의존 방향을 user → global로 맞춤)
public interface AuthenticatedUserLoader {

    // 사용자가 없으면 UsernameNotFoundException (필터는 이를 "인증 없음"으로 처리)
    UserDetails loadUserById(Long userId) throws UsernameNotFoundException;
}
