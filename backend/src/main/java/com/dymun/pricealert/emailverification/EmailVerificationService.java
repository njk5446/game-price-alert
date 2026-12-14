package com.dymun.pricealert.emailverification;

import com.dymun.pricealert.global.exception.ConflictException;
import com.dymun.pricealert.global.exception.TooManyRequestsException;
import com.dymun.pricealert.notification.Notifier;
import com.dymun.pricealert.user.EmailNormalizer;
import com.dymun.pricealert.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;

// 회원가입 전 이메일 인증
// 트랜잭션 없이 순서만 조율: DB 저장(짧은 트랜잭션) → 메일 발송(외부 호출)
// 번호를 먼저 DB에 확정한 뒤에 보내므로, 메일은 나갔는데 DB에는 번호가 없는 상태가 생기지 않음
@Service
@RequiredArgsConstructor
public class EmailVerificationService {

    static final Duration CODE_VALID_FOR = Duration.ofMinutes(5); // 번호 유효 시간
    static final Duration RESEND_COOLDOWN = Duration.ofSeconds(30); // 다시 받기 최소 간격

    private final EmailVerificationRepository emailVerificationRepository;
    private final UserRepository userRepository;
    private final Notifier notifier;

    private final SecureRandom secureRandom = new SecureRandom(); // 추측할 수 없는 번호를 만들기 위해 Random이 아닌 SecureRandom 사용

    // 인증번호 발송: 이미 가입된 이메일이면 메일을 보내지 않고, 너무 자주 요청하면 거부
    public void sendCode(String rawEmail) {
        String email = EmailNormalizer.normalize(rawEmail);

        // 1. 이미 가입된 이메일이면 의미 없는 메일을 보내지 않음 (화면의 중복 확인과 별개로 서버가 직접 확인)
        if (userRepository.existsByEmail(email)) {
            throw new ConflictException("이미 가입된 이메일입니다.");
        }

        // 2. 번호를 만들어 저장: 이미 기록이 있으면 같은 행을 새 번호로 갱신
        LocalDateTime now = LocalDateTime.now();
        String code = generateCode();
        saveCode(email, code, now);

        // 3. 저장이 끝난 뒤에 메일 발송 (실패하면 MailException이 올라가고, 사용자는 간격 후 다시 요청)
        notifier.send(email, "[가격 알림] 이메일 인증번호", buildMessage(code));
    }

    private void saveCode(String email, String code, LocalDateTime now) {
        EmailVerification verification = emailVerificationRepository.findByEmail(email).orElse(null);
        if (verification == null) {
            verification = new EmailVerification(email, code, now, CODE_VALID_FOR);
        } else {
            if (!verification.canResend(now, RESEND_COOLDOWN)) {
                throw new TooManyRequestsException("인증번호는 " + RESEND_COOLDOWN.toSeconds() + "초 후에 다시 요청할 수 있습니다.");
            }
            verification.reissue(code, now, CODE_VALID_FOR);
        }

        try {
            emailVerificationRepository.save(verification);
        } catch (DataIntegrityViolationException e) {
            // 거의 동시에 같은 이메일로 처음 요청이 두 번 들어와 유니크 제약에 걸린 경우: 뒤에 온 요청을 너무 잦은 요청으로 처리
            throw new TooManyRequestsException("잠시 후 다시 요청해 주세요.");
        }
    }

    // 000000~999999: 앞자리가 0이어도 항상 6자리가 되도록 0으로 채움
    private String generateCode() {
        return String.format("%06d", secureRandom.nextInt(1_000_000));
    }

    private String buildMessage(String code) {
        return "인증번호는 [" + code + "] 입니다.\n"
                + CODE_VALID_FOR.toMinutes() + "분 안에 입력해 주세요.\n"
                + "본인이 요청하지 않았다면 이 메일을 무시해 주세요.";
    }
}
