package com.dymun.pricealert.global.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;

// ITAD 호출에 쓰는 RestClient 설정: 타임아웃을 걸어서, ITAD가 느리거나 멈춰도 요청이 무한정 매달리지 않게 함
// ItadClient는 만들어진 RestClient를 주입받아 "무엇을 어떻게 호출하는지"만 담당
@Configuration
public class ItadClientConfig {

    @Bean
    public RestClient itadRestClient(ItadProperties itadProperties) {
        // 연결/응답이 시간 안에 오지 않으면 실패로 처리
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(itadProperties.getConnectTimeout())
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(itadProperties.getReadTimeout());

        return RestClient.builder()
                .baseUrl(itadProperties.getBaseUrl())
                // API 키는 요청마다 쿼리 파라미터로 붙이지 않고 헤더로 한 번만 설정: URL에 키가 들어가면 에러 로그에 키가 찍힐 수 있음
                .defaultHeader("ITAD-API-Key", itadProperties.getKey())
                .requestFactory(requestFactory)
                .build();
    }
}
