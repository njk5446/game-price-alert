package com.dymun.pricealert.email.dto;

import com.dymun.pricealert.global.validation.ValidEmail;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 인증번호 발송 요청 바디
@Getter
@NoArgsConstructor
public class SendCodeRequest {

    @ValidEmail
    private String email;
}
