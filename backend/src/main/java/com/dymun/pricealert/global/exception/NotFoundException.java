package com.dymun.pricealert.global.exception;

// 요청한 대상(게임, 찜 등)을 찾을 수 없을 때 발생하는 예외 - 404로 응답
public class NotFoundException extends RuntimeException {
    public NotFoundException(String message) {
        super(message);
    }
}
