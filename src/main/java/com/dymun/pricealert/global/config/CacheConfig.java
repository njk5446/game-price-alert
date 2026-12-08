package com.dymun.pricealert.global.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

// 캐시 설정: 서버 메모리(Caffeine)에 저장. 서버를 여러 대로 늘리면 Redis 캐시 매니저로 교체 (@Cacheable을 쓰는 서비스 코드는 그대로)
// 캐시마다 키 개수가 달라서 만료 시간과 최대 개수를 따로 설정
@Configuration
@EnableCaching
public class CacheConfig {

    public static final String DEALS_CACHE = "deals";
    public static final String GAME_DETAIL_CACHE = "gameDetail";

    @Bean
    public CacheManager cacheManager() {
        CaffeineCacheManager cacheManager = new CaffeineCacheManager();

        // 할인 목록: 키는 offset, limit 조합 (항목 하나 = 조합 하나의 목록 결과)
        cacheManager.registerCustomCache(DEALS_CACHE, Caffeine.newBuilder()
                .expireAfterWrite(Duration.ofSeconds(10)) // 저장한 지 5분이 지나면 삭제 (그동안은 ITAD를 호출하지 않고 저장된 값을 반환)
                .maximumSize(100)                        // 최대 100개 항목 저장
                .build());

        // 게임 상세: 키는 itadId (게임마다 항목이 하나씩 생기므로 목록보다 크게)
        cacheManager.registerCustomCache(GAME_DETAIL_CACHE, Caffeine.newBuilder()
                .expireAfterWrite(Duration.ofSeconds(10))
                .maximumSize(1000)
                .build());

        return cacheManager;
    }
}
