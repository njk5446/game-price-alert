package com.dymun.pricealert.user;

import com.dymun.pricealert.emailverification.EmailVerificationService;
import com.dymun.pricealert.global.exception.BadRequestException;
import com.dymun.pricealert.global.exception.ConflictException;
import com.dymun.pricealert.global.exception.NotFoundException;
import com.dymun.pricealert.global.security.JwtProvider;
import com.dymun.pricealert.notification.NotificationRepository;
import com.dymun.pricealert.watchlist.WatchlistRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    UserRepository userRepository;

    @Mock
    PasswordEncoder passwordEncoder;

    @Mock
    EmailVerificationService emailVerificationService;

    // 아래 둘은 이 테스트에서 쓰이지 않지만, UserService 생성자가 요구하므로 목으로 채움
    @Mock
    AuthenticationManager authenticationManager;

    @Mock
    JwtProvider jwtProvider;

    @Mock
    WatchlistRepository watchlistRepository;

    @Mock
    NotificationRepository notificationRepository;

    @InjectMocks
    UserService userService;

    @Test
    void 이메일_인증이_안_됐으면_가입할_수_없고_아무것도_저장하지_않는다() {
        doThrow(new BadRequestException("이메일 인증이 필요합니다.")).when(emailVerificationService).checkVerified("a@example.com");

        assertThatThrownBy(() -> userService.signUp("a@example.com", "Passw0rd!"))
                .isInstanceOf(BadRequestException.class);

        verify(userRepository, never()).save(any());
        verify(emailVerificationService, never()).remove(anyString());
    }

    // 인증 확인은 비용이 큰 비밀번호 암호화보다 먼저 해야 함
    @Test
    void 인증_확인에_실패하면_비밀번호를_암호화하지_않는다() {
        doThrow(new BadRequestException("이메일 인증이 필요합니다.")).when(emailVerificationService).checkVerified("a@example.com");

        assertThatThrownBy(() -> userService.signUp("a@example.com", "Passw0rd!"))
                .isInstanceOf(BadRequestException.class);

        verifyNoInteractions(passwordEncoder);
    }

    @Test
    void 가입에_성공하면_저장한_뒤_인증_기록을_삭제한다() {
        when(userRepository.findByEmail("a@example.com")).thenReturn(Optional.empty());
        when(passwordEncoder.encode("Passw0rd!")).thenReturn("encoded");

        userService.signUp("a@example.com", "Passw0rd!");

        // 저장이 끝난 뒤에 삭제해야, 가입이 실패했을 때 인증이 함께 사라지지 않음
        InOrder inOrder = inOrder(emailVerificationService, userRepository);
        inOrder.verify(emailVerificationService).checkVerified("a@example.com");
        inOrder.verify(userRepository).save(any(User.class));
        inOrder.verify(emailVerificationService).remove("a@example.com");
    }

    @Test
    void 이미_가입된_이메일이면_가입에_실패하고_인증_기록은_남긴다() {
        when(userRepository.findByEmail("a@example.com")).thenReturn(Optional.of(new User("a@example.com", "encoded")));

        assertThatThrownBy(() -> userService.signUp("a@example.com", "Passw0rd!"))
                .isInstanceOf(ConflictException.class);

        verify(userRepository, never()).save(any());
        verify(emailVerificationService, never()).remove(anyString());
    }

    @Test
    void 저장_중_유니크_제약에_걸리면_중복으로_처리하고_인증_기록은_남긴다() {
        when(userRepository.findByEmail("a@example.com")).thenReturn(Optional.empty());
        when(passwordEncoder.encode("Passw0rd!")).thenReturn("encoded");
        when(userRepository.save(any(User.class))).thenThrow(new DataIntegrityViolationException("unique"));

        assertThatThrownBy(() -> userService.signUp("a@example.com", "Passw0rd!"))
                .isInstanceOf(ConflictException.class);

        verify(emailVerificationService, never()).remove(anyString());
    }

    @Test
    void 가입할_때도_이메일을_정규화해서_인증_확인과_저장에_쓴다() {
        when(userRepository.findByEmail("a@example.com")).thenReturn(Optional.empty());
        when(passwordEncoder.encode("Passw0rd!")).thenReturn("encoded");

        userService.signUp("  A@Example.COM ", "Passw0rd!");

        verify(emailVerificationService).checkVerified("a@example.com");
        verify(emailVerificationService).remove("a@example.com");
    }

    @Test
    void 탈퇴하면_알림과_찜을_먼저_지우고_사용자를_마지막에_지운다() {
        User user = new User("a@example.com", "encoded");
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("Passw0rd!", "encoded")).thenReturn(true);

        userService.deleteAccount(1L, "Passw0rd!");

        // 찜과 알림이 사용자를 가리키는 외래 키라 순서가 바뀌면 DB가 삭제를 막음
        InOrder order = inOrder(notificationRepository, watchlistRepository, userRepository);
        order.verify(notificationRepository).deleteByUserId(1L);
        order.verify(watchlistRepository).deleteByUserId(1L);
        order.verify(userRepository).delete(user);
    }

    @Test
    void 비밀번호가_틀리면_아무것도_지우지_않는다() {
        User user = new User("a@example.com", "encoded");
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong", "encoded")).thenReturn(false);

        assertThatThrownBy(() -> userService.deleteAccount(1L, "wrong"))
                .isInstanceOf(BadRequestException.class);

        verifyNoInteractions(notificationRepository, watchlistRepository);
        verify(userRepository, never()).delete(any());
    }

    @Test
    void 이미_없는_사용자의_탈퇴는_찾을_수_없다고_응답한다() {
        when(userRepository.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.deleteAccount(1L, "Passw0rd!"))
                .isInstanceOf(NotFoundException.class);

        verifyNoInteractions(notificationRepository, watchlistRepository);
    }
}
