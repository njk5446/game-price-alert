package com.dymun.pricealert.auth.dto;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public class SignupTokenResponse {
    private final String signupToken;
}
