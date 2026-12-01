package com.dymun.pricealert.global.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

// 모든 Controller의 예외를 한 곳에서 처리
@RestControllerAdvice
public class GlobalExceptionHandler {

    // 요청 값이 잘못됨 (형식 오류, 허용되지 않는 값 등)
    @ExceptionHandler(BadRequestException.class)
    public ResponseEntity<ErrorResponse> handleBadRequestException(BadRequestException e) {
        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)  // 400
                .body(new ErrorResponse(e.getMessage()));
    }

    // 요청한 대상을 찾을 수 없음 (게임, 찜 등)
    @ExceptionHandler(NotFoundException.class)
    public ResponseEntity<ErrorResponse> handleNotFoundException(NotFoundException e) {
        return ResponseEntity
                .status(HttpStatus.NOT_FOUND)  // 404
                .body(new ErrorResponse(e.getMessage()));
    }

    // 로그인은 했지만 권한이 없음 (남의 찜 수정 등)
    @ExceptionHandler(ForbiddenException.class)
    public ResponseEntity<ErrorResponse> handleForbiddenException(ForbiddenException e) {
        return ResponseEntity
                .status(HttpStatus.FORBIDDEN)  // 403
                .body(new ErrorResponse(e.getMessage()));
    }

    // 요청 자체는 정상이지만 기존 데이터와 충돌하는 상황 (이메일 중복 등)
    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<ErrorResponse> handleConflictException(ConflictException e) {
        return ResponseEntity
                .status(HttpStatus.CONFLICT)  // 409
                .body(new ErrorResponse(e.getMessage()));
    }

    // 로그인 시 비밀번호가 틀렸을 때
    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<ErrorResponse> handleBadCredentialsException(BadCredentialsException e) {
        return ResponseEntity
                .status(HttpStatus.UNAUTHORIZED)  // 401
                .body(new ErrorResponse("이메일 또는 비밀번호가 올바르지 않습니다"));
    }
}
