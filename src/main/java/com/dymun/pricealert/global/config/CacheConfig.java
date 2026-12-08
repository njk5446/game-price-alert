package com.dymun.pricealert.global.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

// 캐시 설정: 서버 메모리(Caffeine)에 저장
@Configuration
@EnableCaching
public class CacheConfig {

    public static final String DEALS_CACHE = "deals";

    @Bean
    public CacheManager cacheManager() {
        CaffeineCacheManager cacheManager = new CaffeineCacheManager(DEALS_CACHE);
        cacheManager.setCaffeine(Caffeine.newBuilder()
                .expireAfterWrite(Duration.ofSeconds(10)) // 저장한 지 5분이 지나면 삭제 (그동안은 ITAD를 호출하지 않고 저장된 값을 반환)
                .maximumSize(100));                      // 최대 100개까지만 저장 (offset, limit 조합마다 하나씩 저장되므로 상한을 둠)
        return cacheManager;
    }
}
