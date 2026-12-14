package com.dymun.pricealert.user;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

// 이메일 중복 확인 응답
@Getter
@RequiredArgsConstructor
public class CheckEmailResponse {
    private final boolean available; // true면 가입에 사용할 수 있는 이메일
}