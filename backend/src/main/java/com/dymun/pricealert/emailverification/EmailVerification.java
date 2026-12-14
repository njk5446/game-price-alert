package com.dymun.pricealert.emailverification;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.time.Duration;
import java.time.LocalDateTime;

// 회원가입 전 이메일 인증 기록: 이메일 하나당 한 행만 두고, 번호를 다시 보낼 때마다 같은 행을 갱신한다
@Entity
@Table(name = "email_verification")
@NoArgsConstructor(access = AccessLevel.PROTECTED) // JPA가 필요로 하는 기본 생성자
public class EmailVerification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String email; // 공백 제거와 소문자 정규화를 거친 이메일

    // 6자리 번호를 평문으로 저장: 5분짜리 숫자 6자리는 해시해도 오프라인 대입이 바로 가능해서 보호 효과가 거의 없음
    // 실제 방어는 짧은 유효 시간과 틀린 횟수 제한(attemptCount)이 맡는다
    @Column(nullable = false)
    private String code;

    @Column(nullable = false)
    private LocalDateTime expiresAt; // 번호가 유효한 마감 시각

    @Column(nullable = false)
    private int attemptCount; // 번호를 틀린 횟수

    @Column(nullable = false)
    private LocalDateTime lastSentAt; // 마지막으로 번호를 보낸 시각 (다시 받기 간격 제한에 사용)

    private LocalDateTime verifiedAt; // 번호 확인을 마친 시각 (null이면 아직 인증 전)

    public EmailVerification(String email, String code, LocalDateTime now, Duration validFor) {
        this.email = email;
        reissue(code, now, validFor);
    }

    // 새 번호로 갱신: 틀린 횟수와 인증 완료 상태를 처음으로 되돌린다
    public void reissue(String code, LocalDateTime now, Duration validFor) {
        this.code = code;
        this.expiresAt = now.plus(validFor);
        this.attemptCount = 0;
        this.lastSentAt = now;
        this.verifiedAt = null;
    }

    // 마지막 발송 후 정해진 간격이 지났는지 (메일 남발 방지)
    public boolean canResend(LocalDateTime now, Duration cooldown) {
        return !now.isBefore(lastSentAt.plus(cooldown));
    }

    public boolean isExpired(LocalDateTime now) {
        return now.isAfter(expiresAt);
    }

    // 틀린 횟수가 한도에 이르러 더 이상 시도할 수 없는 상태인지
    public boolean isLocked(int maxAttempts) {
        return attemptCount >= maxAttempts;
    }

    public boolean matches(String inputCode) {
        return code.equals(inputCode);
    }

    public void recordFailedAttempt() {
        this.attemptCount++;
    }

    public void markVerified(LocalDateTime now) {
        this.verifiedAt = now;
    }

    // 인증을 마친 뒤 정해진 시간 안인지 (가입은 인증 직후 일정 시간 안에만 가능)
    public boolean isVerifiedWithin(LocalDateTime now, Duration validFor) {
        return verifiedAt != null && now.isBefore(verifiedAt.plus(validFor));
    }

    public String getEmail() {
        return email;
    }
}
