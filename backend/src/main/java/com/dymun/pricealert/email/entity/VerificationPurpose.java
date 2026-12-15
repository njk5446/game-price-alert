package com.dymun.pricealert.email.entity;

// 이메일 인증번호를 어디에 쓰는지: 같은 이메일이라도 용도마다 인증 기록을 따로 두어 번호, 시도 횟수, 잠금이 섞이지 않게 함
public enum VerificationPurpose {
    SIGNUP,          // 회원가입 전 이메일 확인
    PASSWORD_RESET   // 비밀번호 재설정
}
