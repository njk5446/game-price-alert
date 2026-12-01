package com.dymun.pricealert.global.exception;

// 요청 값이 잘못됐을 때 발생하는 예외 (형식 오류, 허용되지 않는 값 등) - 400으로 응답
public class BadRequestException extends RuntimeException {
    public BadRequestException(String message) {
        super(message);
    }
}
