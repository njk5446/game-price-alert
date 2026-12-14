package com.dymun.pricealert.global.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

// 이메일 검증 규칙을 한 곳에 모은 어노테이션: 가입, 인증번호 발송/확인이 모두 같은 규칙을 쓰게 해서
// "인증은 통과했는데 가입에서 형식 오류가 나는" 어긋남을 막음. 규칙을 바꾸려면 이 파일만 고치면 됨
// 아래 세 검사가 각자 안내 문구를 내므로, 어떤 규칙에 걸렸는지 사용자에게 그대로 전달됨
// 255자: users.email 컬럼의 기본 길이
@NotBlank(message = "이메일을 입력해 주세요")
@Email(message = "올바른 이메일 형식이 아닙니다")
@Size(max = 255, message = "이메일은 255자 이하여야 합니다")
@Documented
@Constraint(validatedBy = {}) // 별도 검사 로직 없이 위 세 어노테이션을 조합해서만 동작
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidEmail {

    // Bean Validation이 요구하는 필수 항목 (조합 어노테이션이라 문구는 위 세 검사의 것을 쓰므로 비워 둠)
    String message() default "";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
