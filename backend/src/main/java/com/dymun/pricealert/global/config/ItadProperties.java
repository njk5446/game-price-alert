package com.dymun.pricealert.global.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@Getter
@Setter
@ConfigurationProperties(prefix = "itad.api")
public class ItadProperties {
    private String key;
    private String baseUrl;

    // ITAD 호출 타임아웃 (설정하지 않으면 기본값 사용): ITAD가 느리거나 멈춰도 요청 스레드가 무한정 매달리지 않게 함
    private Duration connectTimeout = Duration.ofSeconds(3); // 연결을 맺는 데 허용하는 시간
    private Duration readTimeout = Duration.ofSeconds(10); // 요청 후 응답을 기다리는 데 허용하는 시간
}
