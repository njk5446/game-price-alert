package com.dymun.pricealert.global.exception;

// 외부 서비스(ITAD 등) 호출이 실패했을 때 발생하는 예외의 공통 부모 - 502로 응답
// 외부 연동 패키지의 예외가 이 클래스를 상속하면, 예외 처리기가 외부 패키지를 알지 않아도 한곳에서 처리할 수 있음
public class ExternalApiException extends RuntimeException {
    public ExternalApiException(String message) {
        super(message);
    }

    public ExternalApiException(String message, Throwable cause) {
        super(message, cause);
    }
}
