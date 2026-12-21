package com.dymun.pricealert.email.service;

import com.dymun.pricealert.global.exception.BadRequestException;
import com.dymun.pricealert.global.exception.TooManyRequestsException;
import com.dymun.pricealert.global.util.EmailNormalizer;
import com.dymun.pricealert.email.entity.EmailVerification;
import com.dymun.pricealert.email.entity.VerificationPurpose;
import com.dymun.pricealert.email.repository.EmailVerificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HexFormat;

// 이메일 인증번호 발급과 확인 (가입, 비밀번호 재설정 등 용도별로 기록을 따로 둠)
// 트랜잭션 없이 순서만 조율: DB 저장(짧은 트랜잭션) → 메일 발송(외부 호출)
// 번호를 먼저 DB에 확정한 뒤에 보내므로, 메일은 나갔는데 DB에는 번호가 없는 상태가 생기지 않음
@Service
@RequiredArgsConstructor
public class EmailVerificationService {

    static final Duration CODE_VALID_FOR = Duration.ofMinutes(5); // 번호 유효 시간
    static final Duration RESEND_COOLDOWN = Duration.ofSeconds(30); // 다시 받기 최소 간격
    static final int MAX_ATTEMPTS = 5; // 번호를 틀릴 수 있는 최대 횟수 (번호가 100만 가지뿐이라 제한이 없으면 대입으로 뚫림)
    // 횟수를 넘기면 이 시간 동안 인증과 번호 재발송을 막음
    // 번호 유효 시간(CODE_VALID_FOR)보다 길어야 함: 잠금이 풀릴 때 예전 번호가 이미 만료되어 있어야, 같은 번호로 후보를 지워 가며 대입하는 것을 막을 수 있음
    static final Duration LOCK_DURATION = Duration.ofMinutes(10);
    // 재설정에서 기록이 없거나 번호가 틀렸거나 만료됐을 때 모두 같은 문구: 문구가 다르면 이 이메일이 가입자인지 알아낼 수 있음
    public static final String INVALID_CODE_MESSAGE = "인증번호가 올바르지 않거나 만료되었습니다.";

    public static final String INVALID_PROOF_MESSAGE = "인증이 만료되었거나 올바르지 않습니다. 처음부터 다시 진행해 주세요.";

    static final Duration VERIFIED_VALID_FOR = Duration.ofMinutes(10); // 인증 후 이 시간 안에 가입해야 함

    private final EmailVerificationRepository emailVerificationRepository;
    private final EmailService emailService;

    private final SecureRandom secureRandom = new SecureRandom(); // 추측할 수 없는 번호를 만들기 위해 Random이 아닌 SecureRandom 사용

    // 인증번호 발송: 너무 자주 요청하면 거부
    // "이미 가입된 이메일인가"는 여기서 판단하지 않음: 사용자 정보는 user 쪽이 알고 있고, 이 서비스가 user를 참조하면 두 패키지가 서로를 부르게 됨 (UserService.sendSignupCode가 먼저 확인)
    public void sendCode(String rawEmail, VerificationPurpose purpose) {
        String email = EmailNormalizer.normalize(rawEmail);

        // 1. 번호를 만들어 저장: 이미 기록이 있으면 같은 행을 새 번호로 갱신
        LocalDateTime now = LocalDateTime.now();
        String code = generateCode();
        saveCode(email, purpose, code, now);

        // 2. 저장이 끝난 뒤에 메일 발송 (실패하면 MailException이 올라가고, 사용자는 간격 후 다시 요청)
        emailService.send(email, subjectOf(purpose), buildMessage(code));
    }

    // 가입용 인증번호를 확인하고 성공하면 가입 토큰을 발급한다.
    public String verifyCode(String rawEmail, String inputCode, VerificationPurpose purpose) {
        String email = EmailNormalizer.normalize(rawEmail);
        LocalDateTime now = LocalDateTime.now();

        EmailVerification verification = emailVerificationRepository.findByEmailAndPurpose(email, purpose)
                .orElseThrow(() -> new BadRequestException("인증번호를 먼저 요청해 주세요."));

        if (verification.isLocked(now)) {
            throw new TooManyRequestsException(lockedMessage(verification.remainingLock(now)));
        }
        if (verification.isExpired(now)) {
            throw new BadRequestException("인증번호가 만료되었습니다. 다시 받아 주세요.");
        }
        if (!verification.matches(inputCode)) {
            // 예외를 던지기 전에 먼저 저장: 틀린 횟수와 잠금이 기록되어야 5번 제한이 동작함
            // 이 서비스에 @Transactional을 붙이면 예외로 롤백되어 횟수가 늘지 않으므로 붙이지 않는다
            verification.recordFailedAttempt(now, MAX_ATTEMPTS, LOCK_DURATION);
            emailVerificationRepository.save(verification);
            throw new BadRequestException(wrongCodeMessage(verification.remainingAttempts(MAX_ATTEMPTS)));
        }

        return issueProofToken(verification, now);
    }

    // 틀렸을 때 안내 문구: 남은 기회를 알려 주고, 마지막 기회까지 썼으면 잠겼다고 알려 줌
    private String wrongCodeMessage(int remaining) {
        if (remaining == 0) {
            return "인증번호가 올바르지 않습니다. 시도 횟수를 모두 사용해서 " + LOCK_DURATION.toMinutes() + "분 동안 인증할 수 없습니다.";
        }
        return "인증번호가 올바르지 않습니다. (남은 시도 " + remaining + "번)";
    }

    // 잠금 안내 문구: 남은 시간은 올림해서 "0분 뒤"처럼 보이지 않게 함
    private String lockedMessage(Duration remaining) {
        long minutes = (remaining.toSeconds() + 59) / 60;
        return "인증 시도 횟수를 초과했습니다. " + minutes + "분 뒤에 다시 시도해 주세요.";
    }

    // 번호 확인(재설정용): 번호가 맞으면 인증 완료로 기록하고, 이후 요청에서 쓸 일회용 토큰을 발급해 돌려줌
    // 기록이 없거나 번호가 틀리거나 만료된 경우는 모두 같은 문구의 400으로 응답함 (verifyCode처럼 남은 횟수나 사유를 알려 주면 가입 여부가 드러남)
    // 이 메서드도 트랜잭션 없이 저장(save)마다 확정함: 틀린 횟수가 예외로 롤백되면 5번 제한이 동작하지 않음
    public String verifyCodeAndIssueToken(String rawEmail, String inputCode, VerificationPurpose purpose) {
        String email = EmailNormalizer.normalize(rawEmail);
        LocalDateTime now = LocalDateTime.now();

        EmailVerification verification = emailVerificationRepository.findByEmailAndPurpose(email, purpose)
                .orElseThrow(() -> new BadRequestException(INVALID_CODE_MESSAGE));

        if (verification.isLocked(now)) {
            throw new TooManyRequestsException(lockedMessage(verification.remainingLock(now)));
        }
        if (verification.isExpired(now)) {
            throw new BadRequestException(INVALID_CODE_MESSAGE);
        }
        if (!verification.matches(inputCode)) {
            verification.recordFailedAttempt(now, MAX_ATTEMPTS, LOCK_DURATION);
            emailVerificationRepository.save(verification);
            throw new BadRequestException(INVALID_CODE_MESSAGE);
        }

        return issueProofToken(verification, now);
    }

    private String issueProofToken(EmailVerification verification, LocalDateTime now) {
        String token = generateProofToken();
        verification.markVerified(now);
        verification.issueProofToken(token);
        emailVerificationRepository.save(verification);
        return token;
    }

    // 인증 사용(재설정용): 번호 확인 때 받은 토큰이 맞고 인증 후 정해진 시간 안이면 기록을 지워 한 번 쓴 인증은 다시 쓸 수 없게 함
    // 이메일만 맞아서는 통과하지 못함: 토큰은 번호를 맞힌 사람만 알고 있음
    public void consumeVerified(String rawEmail, String proofToken, VerificationPurpose purpose) {
        String email = EmailNormalizer.normalize(rawEmail);
        LocalDateTime now = LocalDateTime.now();

        EmailVerification verification = emailVerificationRepository.findByEmailAndPurpose(email, purpose)
                .filter(v -> v.isVerifiedWithin(now, VERIFIED_VALID_FOR) && v.matchesProofToken(proofToken))
                .orElseThrow(() -> new BadRequestException(INVALID_PROOF_MESSAGE));

        emailVerificationRepository.delete(verification);
    }

    // 가입 전 확인: 이 이메일이 최근에 인증됐는지 (아니면 예외)
    public void checkVerified(String rawEmail, VerificationPurpose purpose) {
        String email = EmailNormalizer.normalize(rawEmail);

        boolean verified = emailVerificationRepository.findByEmailAndPurpose(email, purpose)
                .map(v -> v.isVerifiedWithin(LocalDateTime.now(), VERIFIED_VALID_FOR))
                .orElse(false);
        if (!verified) {
            throw new BadRequestException("이메일 인증이 필요합니다.");
        }
    }

    // 가입이 끝난 뒤 인증 기록 삭제: 한 번 쓴 인증은 다시 쓸 수 없게 함
    public void remove(String rawEmail, VerificationPurpose purpose) {
        String email = EmailNormalizer.normalize(rawEmail);
        emailVerificationRepository.findByEmailAndPurpose(email, purpose).ifPresent(emailVerificationRepository::delete);
    }

    private void saveCode(String email, VerificationPurpose purpose, String code, LocalDateTime now) {
        EmailVerification verification = emailVerificationRepository.findByEmailAndPurpose(email, purpose).orElse(null);
        if (verification == null) {
            verification = new EmailVerification(email, purpose, code, now, CODE_VALID_FOR);
        } else {
            // 잠겨 있는 동안 새 번호를 받을 수 있으면 틀린 횟수가 초기화되어 잠금이 의미가 없어지므로 함께 막음
            if (verification.isLocked(now)) {
                throw new TooManyRequestsException(lockedMessage(verification.remainingLock(now)));
            }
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

    // 64자리 16진수(256비트) 무작위 토큰: 추측할 수 없고, 번호(6자리)와 달리 대입이 불가능함
    private String generateProofToken() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    // 000000~999999: 앞자리가 0이어도 항상 6자리가 되도록 0으로 채움
    private String generateCode() {
        return String.format("%06d", secureRandom.nextInt(1_000_000));
    }

    private String subjectOf(VerificationPurpose purpose) {
        return switch (purpose) {
            case SIGNUP -> "[GG Alert] 이메일 인증번호";
            case PASSWORD_RESET -> "[GG Alert] 비밀번호 재설정 인증번호";
        };
    }

    private String buildMessage(String code) {
        return "인증번호는 [" + code + "] 입니다.\n"
                + CODE_VALID_FOR.toMinutes() + "분 안에 입력해 주세요.\n"
                + "본인이 요청하지 않았다면 이 메일을 무시해 주세요.";
    }
}
