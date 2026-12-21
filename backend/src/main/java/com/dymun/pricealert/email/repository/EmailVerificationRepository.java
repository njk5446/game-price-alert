package com.dymun.pricealert.email.repository;

import com.dymun.pricealert.email.entity.EmailVerification;
import com.dymun.pricealert.email.entity.VerificationPurpose;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface EmailVerificationRepository extends JpaRepository<EmailVerification, Long> {
    // 인증번호 발송 및 확인에 사용한다.
    Optional<EmailVerification> findByEmailAndPurpose(String email, VerificationPurpose purpose);

    // 같은 인증 기록을 사용하는 요청은 앞선 트랜잭션이 끝날 때까지 기다린다.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<EmailVerification> findForUpdateByEmailAndPurpose(String email, VerificationPurpose purpose);

    // 회원 탈퇴 시 인증 용도와 관계없이 해당 이메일의 기록만 삭제한다.
    @Modifying
    @Query("DELETE FROM EmailVerification v WHERE v.email = :email")
    void deleteByEmail(@Param("email") String email);
}
