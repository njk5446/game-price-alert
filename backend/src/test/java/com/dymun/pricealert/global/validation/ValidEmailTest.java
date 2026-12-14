package com.dymun.pricealert.global.validation;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class ValidEmailTest {

    // 어노테이션만 따로 검증하기 위한 임시 객체
    static class Target {
        @ValidEmail
        String email;

        Target(String email) {
            this.email = email;
        }
    }

    // Spring 없이 Bean Validation만 사용: DB나 컨텍스트 없이 규칙만 빠르게 검증
    private final Validator validator;

    ValidEmailTest() {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            this.validator = factory.getValidator();
        }
    }

    private Set<ConstraintViolation<Target>> validate(String email) {
        return validator.validate(new Target(email));
    }

    @Test
    void 올바른_이메일은_통과한다() {
        assertThat(validate("a@example.com")).isEmpty();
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
        assertThat(validate(email)).isNotEmpty();
    }

    @Test
    void 이메일이_null이면_거부한다() {
        assertThat(validate(null)).isNotEmpty();
    }

    // 255자는 users.email 컬럼 길이
    // @Email이 아이디 부분은 64자, 도메인의 각 마디는 63자까지만 허용하므로, 형식은 지키면서 전체 길이만 255자/256자로 맞춤
    @Test
    void 이메일이_255자를_넘으면_거부한다() {
        String local = "a".repeat(64);
        String domain255 = "b".repeat(63) + "." + "c".repeat(63) + "." + "d".repeat(62); // 아이디(64) + @(1) + 190 = 255자
        String domain256 = "b".repeat(63) + "." + "c".repeat(63) + "." + "d".repeat(63); // 256자

        assertThat((local + "@" + domain255).length()).isEqualTo(255);
        assertThat(validate(local + "@" + domain255)).isEmpty();
        assertThat(validate(local + "@" + domain256)).isNotEmpty();
    }

    // 조합 어노테이션이어도 어떤 규칙에 걸렸는지 안내 문구가 그대로 나와야 함
    @Test
    void 형식이_틀리면_형식_안내_문구가_나온다() {
        assertThat(validate("abc"))
                .extracting(ConstraintViolation::getMessage)
                .containsExactly("올바른 이메일 형식이 아닙니다");
    }

    @Test
    void 비어_있으면_입력_안내_문구가_나온다() {
        assertThat(validate(""))
                .extracting(ConstraintViolation::getMessage)
                .contains("이메일을 입력해 주세요");
    }
}
