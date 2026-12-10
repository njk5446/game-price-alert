package com.dymun.pricealert.global.exception;

// 로그인은 했지만 해당 대상에 대한 권한이 없을 때 발생하는 예외 (예: 남의 찜 수정) - 403으로 응답
public class ForbiddenException extends RuntimeException {
    public ForbiddenException(String message) {
        super(message);
    }
}
