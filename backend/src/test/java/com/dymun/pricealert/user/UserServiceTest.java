package com.dymun.pricealert.user;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.dymun.pricealert.global.security.JwtProvider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    UserRepository userRepository;

    // 아래 셋은 이메일 중복 확인에는 쓰이지 않지만, UserService 생성자가 요구하므로 목으로 채움
    @Mock
    PasswordEncoder passwordEncoder;

    @Mock
    AuthenticationManager authenticationManager;

    @Mock
    JwtProvider jwtProvider;

    @InjectMocks
    UserService userService;

    @Test
    void 가입되지_않은_이메일은_사용할_수_있다() {
        when(userRepository.existsByEmail("a@example.com")).thenReturn(false);

        assertThat(userService.isEmailAvailable("a@example.com")).isTrue();
    }

    @Test
    void 이미_가입된_이메일은_사용할_수_없다() {
        when(userRepository.existsByEmail("a@example.com")).thenReturn(true);

        assertThat(userService.isEmailAvailable("a@example.com")).isFalse();
    }

    // 가입할 때 저장되는 값(공백 제거, 소문자)과 같은 형태로 조회해야 A@x.com과 a@x.com을 같은 계정으로 판단함
    @Test
    void 대문자와_앞뒤_공백이_섞인_이메일도_정규화한_값으로_조회한다() {
        when(userRepository.existsByEmail("a@example.com")).thenReturn(true);

        boolean available = userService.isEmailAvailable("  A@Example.COM ");

        assertThat(available).isFalse();
        verify(userRepository).existsByEmail("a@example.com");
    }
}
