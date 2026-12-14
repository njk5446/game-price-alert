package com.dymun.pricealert.global.exception;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mail.MailException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.RestClientException;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.ArrayList;
import java.util.List;

// 모든 Controller의 예외를 한 곳에서 처리
// ResponseEntityExceptionHandler를 상속: 스프링 MVC가 던지는 표준 예외(검증 실패, 요청 본문 오류, 파라미터 누락/타입 오류, 404, 405, 415 등)를 기본 처리해 줌
// 그 응답의 모양만 우리 ErrorResponse로 통일하려고 handleExceptionInternal을 재정의
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    // ===== 스프링 MVC 표준 예외: 응답 모양을 ErrorResponse로 통일 =====

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
                                                             HttpStatusCode statusCode, WebRequest request) {
        return ResponseEntity
                .status(statusCode)
                .headers(headers)
                .body(new ErrorResponse(resolveMessage(ex, statusCode)));
    }

    // 예외 종류에 맞는 안내 문구를 만든다
    private String resolveMessage(Exception ex, HttpStatusCode statusCode) {
        // 요청 본문 검증 실패(@Valid): 검사에 실패한 모든 항목의 안내 문구를 모음
        if (ex instanceof MethodArgumentNotValidException e) {
            List<String> messages = new ArrayList<>();
            for (FieldError error : e.getBindingResult().getFieldErrors()) {
                messages.add(error.getDefaultMessage());
            }
            return String.join(", ", messages);
        }
        // 쿼리 파라미터 검증 실패(@RequestParam에 붙인 @NotBlank, @Min 등)
        if (ex instanceof HandlerMethodValidationException e) {
            List<String> messages = new ArrayList<>();
            for (MessageSourceResolvable error : e.getAllErrors()) {
                messages.add(error.getDefaultMessage());
            }
            return String.join(", ", messages);
        }
        // 요청 본문을 읽을 수 없음: JSON 형식이 깨졌거나, 숫자 자리에 문자가 들어온 경우 등
        if (ex instanceof HttpMessageNotReadableException) {
            return "요청 본문 형식이 올바르지 않습니다";
        }
        // 필수 쿼리 파라미터가 없음
        if (ex instanceof MissingServletRequestParameterException e) {
            return "필수 요청 파라미터가 없습니다: " + e.getParameterName();
        }
        // 쿼리 파라미터나 경로 변수의 타입이 맞지 않음 (예: 숫자 자리에 문자)
        if (ex instanceof MethodArgumentTypeMismatchException e) {
            return "'" + e.getName() + "' 값의 형식이 올바르지 않습니다";
        }
        // 그 외 표준 예외는 상태 코드로 구분
        if (statusCode.value() == HttpStatus.NOT_FOUND.value()) {
            return "요청한 경로를 찾을 수 없습니다";
        }
        if (statusCode.value() == HttpStatus.METHOD_NOT_ALLOWED.value()) {
            return "지원하지 않는 요청 방식입니다";
        }
        if (statusCode.value() == HttpStatus.UNSUPPORTED_MEDIA_TYPE.value()) {
            return "지원하지 않는 요청 형식입니다";
        }
        return "요청을 처리할 수 없습니다";
    }

    // ===== 우리가 직접 던지는 예외 =====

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

    // 같은 요청을 너무 자주 보냄 (인증번호 재요청 간격 등)
    @ExceptionHandler(TooManyRequestsException.class)
    public ResponseEntity<ErrorResponse> handleTooManyRequestsException(TooManyRequestsException e) {
        return ResponseEntity
                .status(HttpStatus.TOO_MANY_REQUESTS)  // 429
                .body(new ErrorResponse(e.getMessage()));
    }

    // 메일 서버 연결 실패, 발송 거부 등: 우리 서버 문제가 아니라 메일 서비스 쪽 문제이므로 502
    @ExceptionHandler(MailException.class)
    public ResponseEntity<ErrorResponse> handleMailException(MailException e) {
        log.error("메일 발송 실패", e);
        return ResponseEntity
                .status(HttpStatus.BAD_GATEWAY)  // 502
                .body(new ErrorResponse("메일을 보내지 못했습니다. 잠시 후 다시 시도해 주세요."));
    }

    // 외부 서비스(ITAD) 호출 실패: 5xx, 연결 실패, 타임아웃, 호출 한도 초과 등 - 우리 서버 문제가 아니라 상대 서버 문제이므로 502
    // 여기서 잡으면 스프링이 자동으로 남기던 에러 로그가 사라지므로, 원인을 알 수 있게 직접 남긴다
    @ExceptionHandler({ExternalApiException.class, RestClientException.class})
    public ResponseEntity<ErrorResponse> handleExternalApiException(Exception e) {
        log.error("외부 API 호출 실패", e);
        return ResponseEntity
                .status(HttpStatus.BAD_GATEWAY)  // 502
                .body(new ErrorResponse("가격 정보 서비스에 일시적으로 연결할 수 없습니다. 잠시 후 다시 시도해 주세요."));
    }

    // ===== 인증/인가 예외 =====

    // 로그인 시 비밀번호가 틀렸을 때 (아래 AuthenticationException보다 구체적이라 먼저 적용됨)
    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<ErrorResponse> handleBadCredentialsException(BadCredentialsException e) {
        return ResponseEntity
                .status(HttpStatus.UNAUTHORIZED)  // 401
                .body(new ErrorResponse("이메일 또는 비밀번호가 올바르지 않습니다"));
    }

    // 그 외 인증 실패, 권한 없음: 아래 마지막 안전망(Exception)이 이 예외들을 500으로 바꿔 버리지 않도록 명시적으로 처리
    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ErrorResponse> handleAuthenticationException(AuthenticationException e) {
        return ResponseEntity
                .status(HttpStatus.UNAUTHORIZED)  // 401
                .body(new ErrorResponse("인증에 실패했습니다"));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleAccessDeniedException(AccessDeniedException e) {
        return ResponseEntity
                .status(HttpStatus.FORBIDDEN)  // 403
                .body(new ErrorResponse("접근 권한이 없습니다"));
    }

    // ===== 마지막 안전망 =====

    // 위에서 처리하지 못한 예상 밖의 예외: 내부 정보를 응답에 노출하지 않고 500과 안내 문구만 내려주고, 원인은 로그로 남긴다
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleException(Exception e) {
        log.error("처리되지 않은 예외", e);
        return ResponseEntity
                .status(HttpStatus.INTERNAL_SERVER_ERROR)  // 500
                .body(new ErrorResponse("서버 내부 오류가 발생했습니다. 잠시 후 다시 시도해 주세요."));
    }
}
