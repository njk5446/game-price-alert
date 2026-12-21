package com.dymun.pricealert.email.repository;

import com.dymun.pricealert.email.entity.EmailVerification;
import com.dymun.pricealert.email.entity.VerificationPurpose;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.util.Optional;

public interface EmailVerificationRepository extends JpaRepository<EmailVerification, Long> {
    // 인증번호 발송 및 확인에 사용한다.
    Optional<EmailVerification> findByEmailAndPurpose(String email, VerificationPurpose purpose);

    // 같은 인증 기록을 사용하는 요청은 앞선 트랜잭션이 끝날 때까지 기다린다.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<EmailVerification> findForUpdateByEmailAndPurpose(String email, VerificationPurpose purpose);
}
