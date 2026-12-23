package com.dymun.pricealert.pricecheck.service;

import com.dymun.pricealert.external.itad.ItadClient;
import com.dymun.pricealert.external.itad.dto.ItadPriceResponse;
import com.dymun.pricealert.watchlist.repository.WatchlistRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.when;

// 로컬에서만 실행한다. 서비스와 동일하게 찜마다 별도 커밋하므로 테스트에 @Transactional을 붙이지 않는다.
@EnabledIfEnvironmentVariable(named = "PRICE_DB_BENCHMARK", matches = "true")
@SpringBootTest(properties = {
        "pricecheck.cron=-", "notification.cron=-", "spring.jpa.show-sql=false",
        "itad.api.key=test", "spring.mail.username=test@example.com", "spring.mail.password=test",
        "jwt.secret=0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
        "spring.datasource.url=jdbc:invalid:test"
})
@Testcontainers
class PriceCheckBenchmarkIntegrationTest {
    @Container @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16")
            .withCommand("postgres", "-c", "shared_preload_libraries=pg_stat_statements");

    @Autowired JdbcTemplate jdbc;
    @Autowired PriceCheckService service;
    @Autowired WatchlistRepository watches;
    @Autowired PriceCheckProcessor processor;
    @MockitoBean ItadClient client;

    @Test
    void benchmark() throws Exception {
        try (var connection = jdbc.getDataSource().getConnection()) {
            assertThat(connection.getMetaData().getURL()).isEqualTo(postgres.getJdbcUrl());
        }
        preparePrices();
        if ("true".equals(System.getenv("PRICE_DB_PROFILE"))) {
            jdbc.execute("create extension if not exists pg_stat_statements");
            measure("warmup", service::checkPrices);
            for (int i = 1; i <= 3; i++) profile(i);
            return;
        }
        // 두 방식 모두 예열하고 매 라운드 실행 순서를 바꾼다.
        double[] before = new double[4], after = new double[4];
        measure("warmup-before", this::checkBefore);
        measure("warmup-after", service::checkPrices);
        for (int i = 0; i < before.length; i++) {
            if (i % 2 == 0) {
                before[i] = measure("before", this::checkBefore);
                after[i] = measure("after", service::checkPrices);
            } else {
                after[i] = measure("after", service::checkPrices);
                before[i] = measure("before", this::checkBefore);
            }
        }
        Arrays.sort(before);
        Arrays.sort(after);
        System.out.printf("watches=10000 games=1000 pending=1000 median before=%.3f ms after=%.3f ms%n",
                (before[1] + before[2]) / 2, (after[1] + after[2]) / 2);
    }

    // 실제 Spring 빈을 호출하는 바깥에서 시간을 재야 트랜잭션 커밋까지 포함된다.
    private void profile(int round) {
        class Timings {
            long read, process;
            int calls;
        }
        var times = new Timings();
        var timedRepository = org.mockito.Mockito.mock(WatchlistRepository.class);
        when(timedRepository.findAllWithGameAndUser()).thenAnswer(invocation -> {
            long start = System.nanoTime();
            var result = watches.findAllWithGameAndUser();
            times.read = System.nanoTime() - start;
            return result;
        });
        var timedProcessor = new PriceCheckProcessor(null, null) {
            @Override
            public boolean process(Long id, Integer price, Integer regular, String url) {
                long start = System.nanoTime();
                boolean result = processor.process(id, price, regular, url);
                times.process += System.nanoTime() - start;
                times.calls++;
                return result;
            }
        };
        var timedService = new PriceCheckService(timedRepository, client, timedProcessor);
        double total = measure("profile-" + round, timedService::checkPrices);
        assertThat(times.calls).isEqualTo(10_000);
        System.out.printf("read=%.2f process=%.2f other=%.2f ms%n",
                times.read / 1e6, times.process / 1e6, total - (times.read + times.process) / 1e6);
    }

    private void preparePrices() {
        jdbc.update("insert into users(email,password,created_at) select i || '@example.com','pw',now() from generate_series(1,100) i");
        jdbc.update("insert into games(itad_id,title,created_at) select md5(i::text)::uuid,'Game ' || i,now() from generate_series(1,1000) i");
        var mapper = JsonMapper.builder().build();
        var prices = jdbc.query("select id, itad_id from games order by id", (rs, row) -> mapper.readValue("""
                {"id":"%s","deals":[{"shop":{"id":61},"price":{"amountInt":%d},
                 "regular":{"amountInt":15000},"url":"https://itad.link/test"}]}
                """.formatted(rs.getString("itad_id"), 9000 + rs.getInt("id")), ItadPriceResponse.class));
        Collections.shuffle(prices, new Random(42));
        when(client.pricesForBatch(anyList())).thenReturn(prices);
    }

    private double measure(String label, Runnable batch) {
        // 테스트 컨테이너에서만 초기화. 회원 100명 × 100건, 게임당 10명.
        jdbc.execute("truncate notifications, watchlist restart identity");
        jdbc.update("""
                insert into watchlist(user_id,game_id,target_price,current_price,is_below_target,created_at)
                select 1 + (i / 100), 1 + (i % 1000), 9100, 12000, false, now()
                from generate_series(0,9999) i
                """);
        boolean profile = label.startsWith("profile-");
        if (profile) jdbc.execute("select pg_stat_statements_reset()");
        long start = System.nanoTime();
        batch.run();
        double ms = (System.nanoTime() - start) / 1e6;
        // 검증용 SQL이 섞이기 전에 서버의 실행 통계를 읽는다.
        if (profile) jdbc.query("""
                select calls, total_exec_time, query from pg_stat_statements
                where dbid = (select oid from pg_database where datname=current_database())
                  and query not ilike '%pg_stat_statements%'
                order by calls desc
                """, (org.springframework.jdbc.core.RowCallbackHandler) rs -> {
            System.out.printf("SQL calls=%d serverMs=%.2f %s%n",
                    rs.getLong(1), rs.getDouble(2), rs.getString(3));
        });

        assertThat(jdbc.queryForObject("""
                select count(*) from watchlist where current_price = 9000 + game_id
                  and is_below_target = (game_id <= 100) and last_checked_at is not null
                """, Integer.class)).isEqualTo(10_000);
        assertThat(jdbc.queryForObject("select count(*) from notifications", Integer.class)).isEqualTo(1000);
        assertThat(jdbc.queryForObject("""
                select count(distinct (n.user_id,n.game_id)) from notifications n
                join watchlist w using (user_id,game_id)
                where w.is_below_target and n.status='PENDING' and n.price_at_notification=w.current_price
                """, Integer.class)).isEqualTo(1000);
        System.out.printf("%s %.3f ms%n", label, ms);
        return ms;
    }

    // 016a5ef 직전의 중복 제거와 순차 검색을 재현한다. 모든 게임에 유효한 가격이 있는 조건이다.
    private void checkBefore() {
        var all = watches.findAllWithGameAndUser();
        List<String> ids = new ArrayList<>();
        for (var watch : all) {
            String id = watch.getGame().getItadId().toString();
            if (!ids.contains(id)) ids.add(id);
        }
        var prices = client.pricesForBatch(ids);
        for (var watch : all) {
            String id = watch.getGame().getItadId().toString();
            for (var price : prices) {
                if (price.getId().equals(id)) {
                    var deal = price.getSteamDeal();
                    processor.process(watch.getId(), deal.getPrice().getAmountInt(),
                            deal.getRegular().getAmountInt(), deal.getUrl());
                    break;
                }
            }
        }
    }
}
