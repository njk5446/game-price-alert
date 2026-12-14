package com.dymun.pricealert.global.exception;

// 짧은 시간에 같은 요청을 너무 자주 보냈을 때 발생하는 예외 (예: 인증번호를 연속으로 요청) - 429로 응답
public class TooManyRequestsException extends RuntimeException {
    public TooManyRequestsException(String message) {
        super(message);
    }
}
