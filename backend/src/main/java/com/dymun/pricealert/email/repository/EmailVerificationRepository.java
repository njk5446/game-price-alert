package com.dymun.pricealert.email.repository;

import com.dymun.pricealert.email.entity.EmailVerification;
import com.dymun.pricealert.email.entity.VerificationPurpose;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface EmailVerificationRepository extends JpaRepository<EmailVerification, Long> {
    // 인증번호 발송/확인/사용 때 해당 이메일의 그 용도 인증 기록을 찾음
    Optional<EmailVerification> findByEmailAndPurpose(String email, VerificationPurpose purpose);
}
