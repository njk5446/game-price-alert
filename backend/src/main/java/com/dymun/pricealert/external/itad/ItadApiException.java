package com.dymun.pricealert.external.itad;

import com.dymun.pricealert.global.exception.ExternalApiException;

// ITAD Open API 에러 트래킹을 위한 예외처리
public class ItadApiException extends ExternalApiException {
    public ItadApiException(String message) {
        super(message);
    }

    public ItadApiException(String message, Throwable cause) {
        super(message, cause);
    }
}
