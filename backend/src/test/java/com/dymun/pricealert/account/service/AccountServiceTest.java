package com.dymun.pricealert.account.service;

import com.dymun.pricealert.email.repository.EmailVerificationRepository;
import com.dymun.pricealert.user.repository.UserRepository;
import com.dymun.pricealert.user.entity.User;
import com.dymun.pricealert.global.exception.BadRequestException;
import com.dymun.pricealert.global.exception.NotFoundException;
import com.dymun.pricealert.notification.repository.NotificationRepository;
import com.dymun.pricealert.watchlist.repository.WatchlistRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

    @Mock
    UserRepository userRepository;

    @Mock
    PasswordEncoder passwordEncoder;

    @Mock
    WatchlistRepository watchlistRepository;

    @Mock
    NotificationRepository notificationRepository;

    @Mock
    EmailVerificationRepository emailVerificationRepository;

    @InjectMocks
    AccountService accountService;

    @Test
    void 탈퇴하면_알림과_찜을_먼저_지우고_사용자를_마지막에_지운다() {
        User user = new User("a@example.com", "encoded");
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("Passw0rd!", "encoded")).thenReturn(true);

        accountService.deleteAccount(1L, "Passw0rd!");
        verify(emailVerificationRepository).deleteByEmail("a@example.com");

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

        assertThatThrownBy(() -> accountService.deleteAccount(1L, "wrong"))
                .isInstanceOf(BadRequestException.class);

        verifyNoInteractions(emailVerificationRepository, notificationRepository, watchlistRepository);
        verify(userRepository, never()).delete(any());
    }

    @Test
    void 이미_없는_사용자의_탈퇴는_찾을_수_없다고_응답한다() {
        when(userRepository.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> accountService.deleteAccount(1L, "Passw0rd!"))
                .isInstanceOf(NotFoundException.class);

        verifyNoInteractions(emailVerificationRepository, notificationRepository, watchlistRepository);
    }
}
