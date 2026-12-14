package com.dymun.pricealert.emailverification;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;

class VerifyCodeRequestTest {

    // Spring 없이 Bean Validation만 사용: DB나 컨텍스트 없이 규칙만 빠르게 검증
    private final Validator validator;

    VerifyCodeRequestTest() {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            this.validator = factory.getValidator();
        }
    }

    // setter가 없는 요청 객체라 필드를 직접 지정
    private boolean hasViolation(String email, String code) {
        VerifyCodeRequest req = new VerifyCodeRequest();
        ReflectionTestUtils.setField(req, "email", email);
        ReflectionTestUtils.setField(req, "code", code);
        return !validator.validate(req).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"123456", "000000", "004829"}) // 앞이 0인 번호도 정상
    void 숫자_6자리_번호는_통과한다(String code) {
        assertThat(hasViolation("a@example.com", code)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",         // 빈 값
            "12345",    // 5자리
            "1234567",  // 7자리
            "abcdef",   // 숫자가 아님
            "12 456",   // 공백 포함
            " 123456",  // 앞 공백
    })
    void 숫자_6자리가_아니면_거부한다(String code) {
        assertThat(hasViolation("a@example.com", code)).isTrue();
    }

    @Test
    void 번호가_null이면_거부한다() {
        assertThat(hasViolation("a@example.com", null)).isTrue();
    }

    @Test
    void 이메일_형식이_틀리면_거부한다() {
        assertThat(hasViolation("abc", "123456")).isTrue();
    }
}
