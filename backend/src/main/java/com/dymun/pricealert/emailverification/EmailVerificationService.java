package com.dymun.pricealert.emailverification;

import com.dymun.pricealert.global.exception.BadRequestException;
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
    static final int MAX_ATTEMPTS = 5; // 번호를 틀릴 수 있는 최대 횟수 (번호가 100만 가지뿐이라 제한이 없으면 대입으로 뚫림)
    static final Duration VERIFIED_VALID_FOR = Duration.ofMinutes(10); // 인증 후 이 시간 안에 가입해야 함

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

    // 번호 확인: 맞으면 인증 완료로 기록. 만료, 틀린 횟수 초과, 번호 불일치는 예외
    public void verifyCode(String rawEmail, String inputCode) {
        String email = EmailNormalizer.normalize(rawEmail);
        LocalDateTime now = LocalDateTime.now();

        EmailVerification verification = emailVerificationRepository.findByEmail(email)
                .orElseThrow(() -> new BadRequestException("인증번호를 먼저 요청해 주세요."));

        if (verification.isLocked(MAX_ATTEMPTS)) {
            throw new TooManyRequestsException("인증 시도 횟수를 초과했습니다. 인증번호를 다시 받아 주세요.");
        }
        if (verification.isExpired(now)) {
            throw new BadRequestException("인증번호가 만료되었습니다. 다시 받아 주세요.");
        }
        if (!verification.matches(inputCode)) {
            // 예외를 던지기 전에 먼저 저장: 틀린 횟수가 기록되어야 5번 제한이 동작함
            // 이 서비스에 @Transactional을 붙이면 예외로 롤백되어 횟수가 늘지 않으므로 붙이지 않는다
            verification.recordFailedAttempt();
            emailVerificationRepository.save(verification);
            throw new BadRequestException("인증번호가 올바르지 않습니다.");
        }

        verification.markVerified(now);
        emailVerificationRepository.save(verification);
    }

    // 가입 전 확인: 이 이메일이 최근에 인증됐는지 (아니면 예외)
    public void checkVerified(String rawEmail) {
        String email = EmailNormalizer.normalize(rawEmail);

        boolean verified = emailVerificationRepository.findByEmail(email)
                .map(v -> v.isVerifiedWithin(LocalDateTime.now(), VERIFIED_VALID_FOR))
                .orElse(false);
        if (!verified) {
            throw new BadRequestException("이메일 인증이 필요합니다.");
        }
    }

    // 가입이 끝난 뒤 인증 기록 삭제: 한 번 쓴 인증은 다시 쓸 수 없게 함
    public void remove(String rawEmail) {
        String email = EmailNormalizer.normalize(rawEmail);
        emailVerificationRepository.findByEmail(email).ifPresent(emailVerificationRepository::delete);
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
