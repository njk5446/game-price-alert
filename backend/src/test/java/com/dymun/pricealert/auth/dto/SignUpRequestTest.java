package com.dymun.pricealert.auth.dto;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class SignUpRequestTest {

    // Spring 없이 Bean Validation만 사용: DB나 컨텍스트 없이 규칙만 빠르게 검증
    private final Validator validator;

    SignUpRequestTest() {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            this.validator = factory.getValidator();
        }
    }

    // 이메일은 항상 유효한 값으로 두고 비밀번호만 바꿔서, 비밀번호 규칙만 검증
    // (setter가 없는 요청 객체라 필드를 직접 지정)
    private SignUpRequest request(String password) {
        SignUpRequest req = new SignUpRequest();
        ReflectionTestUtils.setField(req, "email", "a@example.com");
        ReflectionTestUtils.setField(req, "password", password);
        ReflectionTestUtils.setField(req, "signupToken", "a".repeat(64));
        return req;
    }

    @Test
    void 가입_토큰이_64자리_소문자_16진수이면_통과한다() {
        SignUpRequest req = request("Abcdef1!");
        ReflectionTestUtils.setField(req, "signupToken", "0123456789abcdef".repeat(4));
        assertThat(validator.validate(req)).isEmpty();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "abc"})
    void 가입_토큰이_없거나_형식이_잘못되면_거부한다(String token) {
        SignUpRequest req = request("Abcdef1!");
        ReflectionTestUtils.setField(req, "signupToken", token);
        assertThat(validator.validate(req))
                .extracting(v -> v.getPropertyPath().toString()).contains("signupToken");
    }

    @Test
    void 가입_토큰은_길이와_허용_문자를_모두_검사한다() {
        for (String token : new String[]{"a".repeat(63), "a".repeat(65), "A".repeat(64), "g".repeat(64)}) {
            assertThat(validator.validateValue(SignUpRequest.class, "signupToken", token))
                    .as("signupToken=%s", token).isNotEmpty();
        }
    }

    private boolean hasPasswordViolation(String password) {
        Set<ConstraintViolation<SignUpRequest>> violations = validator.validate(request(password));
        return violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("password"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Abcdef1!",         // 정확히 8자(최소 경계)
            "P@ssw0rd#2026",    // 여러 종류의 특수문자
            "abc123!@#",        // 대문자 없이 소문자만 있어도 영문으로 인정
    })
    void 규칙을_지킨_비밀번호는_통과한다(String password) {
        assertThat(hasPasswordViolation(password)).isFalse();
    }

    @Test
    void 최대_길이_64자_비밀번호는_통과한다() {
        assertThat(hasPasswordViolation("Aa1!".repeat(16))).isFalse();
    }

    @Test
    void 최대_길이를_넘는_비밀번호는_거부한다() {
        assertThat(hasPasswordViolation("Aa1!".repeat(16) + "a")).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Abcde1!",          // 7자(너무 짧음)
            "Abcdefg1",         // 특수문자 없음
            "Abcdefg!",         // 숫자 없음
            "12345678!",        // 영문 없음
            "Abcd123!가",       // 한글 포함(BCrypt 72바이트 한도를 넘길 수 있어서 막음)
            "Abc 123!x",        // 공백 포함
            "",                 // 빈 값
            "        ",         // 공백만
    })
    void 규칙을_어긴_비밀번호는_거부한다(String password) {
        assertThat(hasPasswordViolation(password)).isTrue();
    }

    @Test
    void 비밀번호가_null이면_거부한다() {
        assertThat(hasPasswordViolation(null)).isTrue();
    }
}
