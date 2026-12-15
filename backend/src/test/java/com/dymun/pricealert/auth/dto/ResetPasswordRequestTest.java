package com.dymun.pricealert.auth.dto;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class ResetPasswordRequestTest {

    private final Validator validator;

    ResetPasswordRequestTest() {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            this.validator = factory.getValidator();
        }
    }

    private boolean hasViolation(String token, String newPassword, String property) {
        ResetPasswordRequest req = new ResetPasswordRequest();
        ReflectionTestUtils.setField(req, "email", "a@example.com");
        ReflectionTestUtils.setField(req, "resetToken", token);
        ReflectionTestUtils.setField(req, "newPassword", newPassword);
        Set<ConstraintViolation<ResetPasswordRequest>> violations = validator.validate(req);
        return violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals(property));
    }

    private static final String VALID_TOKEN = "a1b2c3d4".repeat(8);

    @Test
    void 유효한_토큰과_새_비밀번호는_통과한다() {
        assertThat(hasViolation(VALID_TOKEN, "NewPassw0rd!", "resetToken")).isFalse();
        assertThat(hasViolation(VALID_TOKEN, "NewPassw0rd!", "newPassword")).isFalse();
    }

    // 형식이 틀린 토큰은 DB를 조회하기 전에 걸러짐
    @ParameterizedTest
    @ValueSource(strings = {"", "123456", "ZZZZ", "A1B2C3D4A1B2C3D4A1B2C3D4A1B2C3D4A1B2C3D4A1B2C3D4A1B2C3D4A1B2C3D4"})
    void 소문자_16진수_64자리가_아닌_토큰은_거부한다(String token) {
        assertThat(hasViolation(token, "NewPassw0rd!", "resetToken")).isTrue();
    }

    // 가입과 같은 정책: 8~64자, 영문, 숫자, 특수문자 포함, 한글과 공백 불가
    @ParameterizedTest
    @ValueSource(strings = {"Sh0rt!", "NoDigits!!", "nospecial1A", "한글Passw0rd!", "Pass w0rd!"})
    void 가입과_같은_비밀번호_정책을_적용한다(String password) {
        assertThat(hasViolation(VALID_TOKEN, password, "newPassword")).isTrue();
    }
}
