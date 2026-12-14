package com.dymun.pricealert.user;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;

class CheckEmailRequestTest {

    // Spring 없이 Bean Validation만 사용: DB나 컨텍스트 없이 규칙만 빠르게 검증
    private final Validator validator;

    CheckEmailRequestTest() {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            this.validator = factory.getValidator();
        }
    }

    // setter가 없는 요청 객체라 필드를 직접 지정
    private boolean hasViolation(String email) {
        CheckEmailRequest req = new CheckEmailRequest();
        ReflectionTestUtils.setField(req, "email", email);
        return !validator.validate(req).isEmpty();
    }

    @Test
    void 올바른_이메일은_통과한다() {
        assertThat(hasViolation("a@example.com")).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",                 // 빈 값
            "   ",              // 공백만
            "abc",              // @ 없음
            "a@",               // 도메인 없음
            "@example.com",     // 아이디 없음
    })
    void 올바르지_않은_이메일은_거부한다(String email) {
        assertThat(hasViolation(email)).isTrue();
    }

    @Test
    void 이메일이_null이면_거부한다() {
        assertThat(hasViolation(null)).isTrue();
    }

    // SignUpRequest와 같은 255자 한도: 확인은 통과했는데 가입에서 거부되는 어긋남을 막기 위해서
    // @Email이 아이디 부분은 64자, 도메인의 각 마디는 63자까지만 허용하므로, 형식은 지키면서 전체 길이만 255자/256자로 맞춤
    @Test
    void 이메일이_255자를_넘으면_거부한다() {
        String local = "a".repeat(64);
        String domain255 = "b".repeat(63) + "." + "c".repeat(63) + "." + "d".repeat(62); // 아이디(64) + @(1) + 190 = 255자
        String domain256 = "b".repeat(63) + "." + "c".repeat(63) + "." + "d".repeat(63); // 256자

        assertThat((local + "@" + domain255).length()).isEqualTo(255);
        assertThat(hasViolation(local + "@" + domain255)).isFalse();
        assertThat(hasViolation(local + "@" + domain256)).isTrue();
    }
}
