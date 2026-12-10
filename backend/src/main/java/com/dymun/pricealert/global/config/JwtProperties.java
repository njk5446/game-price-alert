package com.dymun.pricealert.global.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@Getter
@Setter
@ConfigurationProperties(prefix = "jwt")
public class JwtProperties {
    private String secret; // 서명 키
    private Duration expiration = Duration.ofMinutes(30); // 토큰 유효 시간
}