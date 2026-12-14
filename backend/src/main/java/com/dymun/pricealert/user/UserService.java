package com.dymun.pricealert.user;

import com.dymun.pricealert.emailverification.EmailVerificationService;
import com.dymun.pricealert.global.exception.BadRequestException;
import com.dymun.pricealert.global.exception.ConflictException;
import com.dymun.pricealert.global.exception.NotFoundException;
import com.dymun.pricealert.global.security.JwtProvider;
import com.dymun.pricealert.notification.NotificationRepository;
import com.dymun.pricealert.watchlist.WatchlistRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtProvider jwtProvider;
    private final EmailVerificationService emailVerificationService;
    private final WatchlistRepository watchlistRepository;
    private final NotificationRepository notificationRepository;

    // 회원가입: 이메일 인증 확인 → 중복 체크 → 비밀번호 암호화해서 저장 → 인증 기록 삭제
    public void signUp(String rawEmail, String rawPassword) {
        String email = normalizeEmail(rawEmail);

        // 1. 이메일 인증을 마쳤는지 확인: 프론트에서 막아도 API를 직접 호출하면 우회할 수 있으므로 서버가 최종 확인
        emailVerificationService.checkVerified(email);

        // 2. 이메일 중복 체크
        if (userRepository.findByEmail(email).isPresent()) {
            throw new ConflictException("이미 가입된 이메일입니다.");
        }

        // 3. 비밀번호 암호화
        String encodedPassword = passwordEncoder.encode(rawPassword);

        // 4. User 생성 및 저장 (확인 이후 같은 이메일이 동시에 가입되어 유니크 제약에 걸리면 중복으로 처리)
        User newUser = new User(email, encodedPassword);
        try {
            userRepository.save(newUser);
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("이미 가입된 이메일입니다.");
        }

        // 5. 가입이 성공한 뒤에만 인증 기록 삭제: 한 번 쓴 인증은 다시 쓸 수 없게 함 (가입이 실패하면 인증은 남겨서 다시 시도할 수 있음)
        emailVerificationService.remove(email);
    }

    // 로그인: 인증에 성공하면 JWT 발급
    public String login(String rawEmail, String rawPassword) {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(normalizeEmail(rawEmail), rawPassword)
        );
        CustomUserDetails principal = (CustomUserDetails) authentication.getPrincipal();
        return jwtProvider.createToken(principal.getUserId());
    }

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

    // 정리 규칙은 이메일 인증과 공유하므로 EmailNormalizer에 있음
    private String normalizeEmail(String email) {
        return EmailNormalizer.normalize(email);
    }
}
