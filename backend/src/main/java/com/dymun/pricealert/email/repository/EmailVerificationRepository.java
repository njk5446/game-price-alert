package com.dymun.pricealert.email.repository;

import com.dymun.pricealert.email.entity.EmailVerification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface EmailVerificationRepository extends JpaRepository<EmailVerification, Long> {
    // 인증번호 발송/확인/가입 때 해당 이메일의 인증 기록을 찾음
    Optional<EmailVerification> findByEmail(String email);
}
