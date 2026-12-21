package com.dymun.pricealert.auth.service;

import com.dymun.pricealert.email.entity.VerificationPurpose;
import com.dymun.pricealert.email.service.EmailVerificationService;
import com.dymun.pricealert.global.exception.BadRequestException;
import com.dymun.pricealert.global.exception.ConflictException;
import com.dymun.pricealert.global.exception.TooManyRequestsException;
import com.dymun.pricealert.global.security.JwtProvider;
import com.dymun.pricealert.global.util.EmailNormalizer;
import com.dymun.pricealert.user.security.CustomUserDetails;
import com.dymun.pricealert.user.entity.User;
import com.dymun.pricealert.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

// 인증(가입, 로그인)을 맡음. 사용자 정보는 user 패키지, 이메일 인증은 email 패키지에 있고
// auth가 둘을 쓰는 방향만 있어서(auth → user, auth → email) 서로를 부르는 순환이 없음
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtProvider jwtProvider;
    private final EmailVerificationService emailVerificationService;

    // 가입용 인증번호 발송: 이미 가입된 이메일이면 의미 없는 메일을 보내지 않음 (화면의 중복 확인과 별개로 서버가 직접 확인)
    // 가입 여부는 사용자 정보라서 여기서 확인하고, 이메일 인증은 번호 발송만 맡음
    public void sendSignupCode(String rawEmail) {
        String email = EmailNormalizer.normalize(rawEmail);
        if (userRepository.existsByEmail(email)) {
            throw new ConflictException("이미 가입된 이메일입니다.");
        }
        emailVerificationService.sendCode(email, VerificationPurpose.SIGNUP);
    }

    public String verifySignupCode(String rawEmail, String code) {
        return emailVerificationService.verifyCode(rawEmail, code, VerificationPurpose.SIGNUP);
    }

    // 회원가입: 이메일 인증 확인 → 중복 체크 → 비밀번호 암호화해서 저장 → 인증 기록 삭제
    public void signUp(String rawEmail, String rawPassword) {
        String email = EmailNormalizer.normalize(rawEmail);

        // 1. 이메일 인증을 마쳤는지 확인: 프론트에서 막아도 API를 직접 호출하면 우회할 수 있으므로 서버가 최종 확인
        emailVerificationService.checkVerified(email, VerificationPurpose.SIGNUP);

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
        emailVerificationService.remove(email, VerificationPurpose.SIGNUP);
    }

    // 재설정용 인증번호 발송: 가입된 이메일일 때만 메일을 보냄
    // 가입되지 않은 이메일이거나, 너무 자주 요청하거나, 잠겨 있어도 호출한 쪽에는 똑같이 성공으로 응답함 (응답이 다르면 가입 여부를 알아낼 수 있음)
    public void sendPasswordResetCode(String rawEmail) {
        String email = EmailNormalizer.normalize(rawEmail);
        if (!userRepository.existsByEmail(email)) {
            return;
        }
        try {
            emailVerificationService.sendCode(email, VerificationPurpose.PASSWORD_RESET);
        } catch (TooManyRequestsException e) {
            // 간격 제한, 잠금, 동시 요청 충돌은 조용히 넘김: 잠금 중에 새 번호를 받을 수 있으면 틀린 횟수가 초기화되어 잠금이 의미가 없어지므로 발송 자체는 막힌 상태
        }
    }

    // 재설정 인증번호 확인: 번호가 맞으면 재설정 요청에 쓸 토큰을 돌려줌 (사유와 상관없이 실패 문구는 같음)
    public String verifyPasswordResetCode(String rawEmail, String code) {
        return emailVerificationService.verifyCodeAndIssueToken(rawEmail, code, VerificationPurpose.PASSWORD_RESET);
    }

    // 비밀번호 재설정: 토큰 확인(맞으면 인증 기록 폐기) → 새 비밀번호를 암호화해서 저장
    // 인증 기록을 먼저 지우는 이유: 비밀번호 변경이 실패해도 그 인증은 다시 쓸 수 없게 하려는 것 (이 경우 사용자는 인증번호를 새로 받으면 됨)
    public void resetPassword(String rawEmail, String resetToken, String newPassword) {
        String email = EmailNormalizer.normalize(rawEmail);

        emailVerificationService.consumeVerified(email, resetToken, VerificationPurpose.PASSWORD_RESET);

        // 인증은 맞았는데 그 사이 탈퇴했다면 인증이 틀린 것과 같은 문구로 응답
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new BadRequestException(EmailVerificationService.INVALID_PROOF_MESSAGE));
        user.changePassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);
    }

    // 로그인: 인증에 성공하면 JWT 발급
    public String login(String rawEmail, String rawPassword) {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(EmailNormalizer.normalize(rawEmail), rawPassword)
        );
        CustomUserDetails principal = (CustomUserDetails) authentication.getPrincipal();
        return jwtProvider.createToken(principal.getUserId());
    }
}
