package com.dymun.pricealert.global.util;

import java.util.Locale;

// 이메일은 앞뒤 공백을 지우고 소문자로 통일해서 저장/조회: A@x.com과 a@x.com이 다른 계정으로 가입되는 것을 막음
// 가입, 로그인, 이메일 인증, 비밀번호 재설정이 모두 같은 규칙을 쓰도록 한 곳에 둠 (user와 인증 패키지가 서로를 참조하지 않도록 공통 위치에 둠)
public final class EmailNormalizer {

    private EmailNormalizer() {}

    public static String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
