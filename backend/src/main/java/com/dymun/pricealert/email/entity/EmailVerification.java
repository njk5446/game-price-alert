package com.dymun.pricealert.email.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.LocalDateTime;

// 이메일 인증 기록: (이메일, 용도) 하나당 한 행만 두고, 번호를 다시 보낼 때마다 같은 행을 갱신한다
@Entity
@Table(name = "email_verification",
        uniqueConstraints = @UniqueConstraint(name = "uk_email_verification_email_purpose", columnNames = {"email", "purpose"}))
@NoArgsConstructor(access = AccessLevel.PROTECTED) // JPA가 필요로 하는 기본 생성자
public class EmailVerification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String email; // 공백 제거와 소문자 정규화를 거친 이메일

    @Enumerated(EnumType.STRING) // 순서(숫자)가 아닌 이름으로 저장: enum 순서가 바뀌어도 기존 데이터가 어긋나지 않음
    @Column(nullable = false)
    private VerificationPurpose purpose; // 인증번호의 용도

    // 6자리 번호를 평문으로 저장: 5분짜리 숫자 6자리는 해시해도 오프라인 대입이 바로 가능해서 보호 효과가 거의 없음
    // 실제 방어는 짧은 유효 시간과 틀린 횟수 제한(attemptCount, lockedUntil)이 맡는다
    @Column(nullable = false)
    private String code;

    @Column(nullable = false)
    private LocalDateTime expiresAt; // 번호가 유효한 마감 시각

    @Column(nullable = false)
    private int attemptCount; // 번호를 틀린 횟수

    @Column(nullable = false)
    private LocalDateTime lastSentAt; // 마지막으로 번호를 보낸 시각 (다시 받기 간격 제한에 사용)

    private LocalDateTime verifiedAt; // 번호 확인을 마친 시각 (null이면 아직 인증 전)

    private LocalDateTime lockedUntil; // 틀린 횟수 초과로 인증이 막힌 마감 시각 (null이면 잠기지 않음)

    // 번호 확인에 성공한 사람에게만 준 일회용 증표 (null이면 발급 전): 확인과 사용이 다른 요청일 때 "확인한 바로 그 사람"인지 구분하기 위함
    private String proofToken;

    public EmailVerification(String email, VerificationPurpose purpose, String code, LocalDateTime now, Duration validFor) {
        this.email = email;
        this.purpose = purpose;
        reissue(code, now, validFor);
    }

    // 새 번호로 갱신: 틀린 횟수, 잠금, 인증 완료 상태를 처음으로 되돌린다 (잠겨 있는 동안에는 서비스가 갱신을 막음)
    public void reissue(String code, LocalDateTime now, Duration validFor) {
        this.code = code;
        this.expiresAt = now.plus(validFor);
        this.attemptCount = 0;
        this.lastSentAt = now;
        this.verifiedAt = null;
        this.lockedUntil = null;
        this.proofToken = null;
    }

    // 마지막 발송 후 정해진 간격이 지났는지 (메일 남발 방지)
    public boolean canResend(LocalDateTime now, Duration cooldown) {
        return !now.isBefore(lastSentAt.plus(cooldown));
    }

    public boolean isExpired(LocalDateTime now) {
        return now.isAfter(expiresAt);
    }

    // 틀린 횟수 초과로 인증이 막혀 있는 상태인지
    public boolean isLocked(LocalDateTime now) {
        return lockedUntil != null && now.isBefore(lockedUntil);
    }

    // 잠금이 풀릴 때까지 남은 시간 (잠겨 있을 때만 호출)
    public Duration remainingLock(LocalDateTime now) {
        return Duration.between(now, lockedUntil);
    }

    // 앞으로 더 틀릴 수 있는 횟수 (사용자에게 남은 기회를 알려 주기 위함)
    public int remainingAttempts(int maxAttempts) {
        return Math.max(0, maxAttempts - attemptCount);
    }

    public boolean matches(String inputCode) {
        return code.equals(inputCode);
    }

    // 틀린 횟수를 올리고, 한도에 이르면 잠근다
    public void recordFailedAttempt(LocalDateTime now, int maxAttempts, Duration lockFor) {
        this.attemptCount++;
        if (attemptCount >= maxAttempts) {
            this.lockedUntil = now.plus(lockFor);
        }
    }

    public void markVerified(LocalDateTime now) {
        this.verifiedAt = now;
    }

    // 인증을 마친 뒤 정해진 시간 안인지 (가입은 인증 직후 일정 시간 안에만 가능)
    public boolean isVerifiedWithin(LocalDateTime now, Duration validFor) {
        return verifiedAt != null && now.isBefore(verifiedAt.plus(validFor));
    }

    public void issueProofToken(String token) {
        this.proofToken = token;
    }

    // 시간이 일정한 비교: 일치하는 앞부분 길이로 값을 추측하지 못하게 함
    public boolean matchesProofToken(String input) {
        return proofToken != null && input != null
                && MessageDigest.isEqual(proofToken.getBytes(StandardCharsets.UTF_8), input.getBytes(StandardCharsets.UTF_8));
    }

    public String getEmail() {
        return email;
    }

    public VerificationPurpose getPurpose() {
        return purpose;
    }
}
