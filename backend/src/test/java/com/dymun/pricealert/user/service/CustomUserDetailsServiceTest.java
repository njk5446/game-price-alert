package com.dymun.pricealert.user.service;

import com.dymun.pricealert.user.entity.User;
import com.dymun.pricealert.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.CredentialsExpiredException;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomUserDetailsServiceTest {

    @Mock
    UserRepository userRepository;

    @InjectMocks
    CustomUserDetailsService service;

    @Test
    void 비밀번호를_바꾼_적이_없으면_토큰을_받아준다() {
        User user = new User("a@example.com", "pw");
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));

        assertThat(service.loadUserById(1L, Instant.now().minusSeconds(3600))).isNotNull();
    }

    @Test
    void 비밀번호를_바꾸기_전에_발급된_토큰은_거절한다() {
        User user = new User("a@example.com", "pw");
        user.changePassword("new"); // 지금 비밀번호를 바꿈
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> service.loadUserById(1L, Instant.now().minusSeconds(60)))
                .isInstanceOf(CredentialsExpiredException.class);
    }

    @Test
    void 비밀번호를_바꾼_뒤에_발급된_토큰은_받아준다() {
        User user = new User("a@example.com", "pw");
        user.changePassword("new");
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));

        assertThat(service.loadUserById(1L, Instant.now().plusSeconds(1))).isNotNull();
    }

    @Test
    void 비밀번호를_바꾼_같은_초에_받은_토큰은_받아준다() {
        // JWT 발급 시각은 초 단위: 변경 직후 같은 초에 새로 로그인해 받은 토큰이 거절되면 안 됨
        User user = new User("a@example.com", "pw");
        user.changePassword("new");
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));

        assertThat(service.loadUserById(1L, Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS))).isNotNull();
    }

    @Test
    void 사용자가_없으면_거절한다() {
        when(userRepository.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.loadUserById(1L, Instant.now()))
                .isInstanceOf(UsernameNotFoundException.class);
    }
}
