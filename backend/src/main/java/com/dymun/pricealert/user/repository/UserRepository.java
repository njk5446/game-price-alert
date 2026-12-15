package com.dymun.pricealert.user.repository;

import com.dymun.pricealert.user.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    // 로그인 시, 사용자가 이메일 비번 입력 후 일치하면 로그인 성공
    Optional<User> findByEmail(String email);

    // 인증번호 발송 전 중복 확인용: 사용자 정보를 읽어 오지 않고 있는지 여부만 확인
    boolean existsByEmail(String email);
}
