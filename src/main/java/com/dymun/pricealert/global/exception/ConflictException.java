package com.dymun.pricealert.global.exception;

// 요청은 정상이지만 이미 존재하는 데이터와 충돌할 때 발생하는 예외 (예: 이미 가입된 이메일) - 409로 응답
public class ConflictException extends RuntimeException {
    public ConflictException(String message) {
        super(message);
    }
}
