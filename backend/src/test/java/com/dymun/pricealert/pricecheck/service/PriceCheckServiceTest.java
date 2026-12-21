package com.dymun.pricealert.pricecheck.service;

import com.dymun.pricealert.external.itad.ItadClient;
import com.dymun.pricealert.external.itad.dto.ItadPriceResponse;
import com.dymun.pricealert.game.entity.Game;
import com.dymun.pricealert.watchlist.entity.Watchlist;
import com.dymun.pricealert.watchlist.repository.WatchlistRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.json.JsonMapper;

import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class PriceCheckServiceTest {
    private final WatchlistRepository repository = mock(WatchlistRepository.class);
    private final JsonMapper mapper = JsonMapper.builder().build();

    private Watchlist watch(long id, Game game) {
        Watchlist watch = new Watchlist(null, game, 10000);
        ReflectionTestUtils.setField(watch, "id", id);
        return watch;
    }

    private ItadPriceResponse price(Game game, int amount) {
        return mapper.readValue("""
                {"id":"%s","deals":[{"shop":{"id":61},"price":{"amountInt":%d}}]}
                """.formatted(game.getItadId(), amount), ItadPriceResponse.class);
    }

    @Test
    void requestsEachGameOnceAndUsesFirstMatchForEveryWatch() {
        Game a = new Game(UUID.randomUUID(), "A", null, null);
        Game b = new Game(UUID.randomUUID(), "B", null, null);
        Game missing = new Game(UUID.randomUUID(), "C", null, null);
        when(repository.findAllWithGameAndUser()).thenReturn(List.of(
                watch(1, a), watch(2, b), watch(3, a), watch(4, missing)));
        ItadClient client = mock(ItadClient.class);
        PriceCheckProcessor processor = mock(PriceCheckProcessor.class);
        when(client.pricesForBatch(List.of(a.getItadId().toString(), b.getItadId().toString(),
                missing.getItadId().toString()))).thenReturn(List.of(price(b, 8000), price(a, 9000), price(a, 7000)));

        new PriceCheckService(repository, client, processor).checkPrices();

        verify(processor).process(1L, 9000, null, null);
        verify(processor).process(2L, 8000, null, null);
        verify(processor).process(3L, 9000, null, null);
        verifyNoMoreInteractions(processor);
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void 찜마다_처리_결과와_건너뛴_이유를_한_번씩_집계한다(CapturedOutput output) {
        Game game = new Game(UUID.randomUUID(), "Game", null, null);
        Game missing = new Game(UUID.randomUUID(), "Missing", null, null);
        Game noSteam = new Game(UUID.randomUUID(), "No Steam", null, null);
        when(repository.findAllWithGameAndUser()).thenReturn(List.of(
                watch(1, game), watch(2, game), watch(3, game), watch(4, missing), watch(5, missing), watch(6, noSteam)));
        ItadClient client = mock(ItadClient.class);
        ItadPriceResponse empty = mapper.readValue("""
                {"id":"%s","deals":[]}
                """.formatted(noSteam.getItadId()), ItadPriceResponse.class);
        when(client.pricesForBatch(anyList())).thenReturn(List.of(price(game, 9000), empty));
        PriceCheckProcessor processor = mock(PriceCheckProcessor.class);
        when(processor.process(1L, 9000, null, null)).thenThrow(new IllegalStateException("처리 실패"));
        when(processor.process(2L, 9000, null, null)).thenReturn(false);
        when(processor.process(3L, 9000, null, null)).thenReturn(true);

        new PriceCheckService(repository, client, processor).checkPrices();

        assertThat(output.getAll()).contains(
                "가격 체크 완료 - 전체 6건, 성공 1건, 처리 실패 1건, 가격 응답 없음 2건, Steam 가격 없음 1건, 삭제된 찜 1건");
    }

    // 로컬 비교 전용. 외부 요청과 DB 쓰기를 제외한 checkPrices 실행 시간을 측정한다.
    @Test
    @EnabledIfEnvironmentVariable(named = "PRICE_BENCHMARK", matches = "true")
    void benchmark() {
        measure(1000, 100);
        measure(10000, 1000);
        measure(10000, 10000);
    }

    private void measure(int count, int unique) {
        Random random = new Random(42);
        List<Game> games = new ArrayList<>();
        List<ItadPriceResponse> prices = new ArrayList<>();
        for (int i = 0; i < unique; i++) {
            Game game = new Game(new UUID(random.nextLong(), random.nextLong()), "Game", null, null);
            games.add(game);
            prices.add(price(game, i + 1));
        }
        Collections.shuffle(prices, random);
        List<Watchlist> watches = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            watches.add(watch(i, games.get(i % unique)));
        }
        when(repository.findAllWithGameAndUser()).thenReturn(watches);
        ItadClient client = new ItadClient(null) {
            @Override
            public List<ItadPriceResponse> pricesForBatch(List<String> ids) {
                assertEquals(unique, ids.size());
                return prices;
            }
        };
        int[] actual = new int[count];
        PriceCheckProcessor processor = new PriceCheckProcessor(null, null) {
            @Override
            public boolean process(Long id, Integer amount, Integer regular, String url) {
                actual[id.intValue()] = amount;
                return true;
            }
        };
        PriceCheckService service = new PriceCheckService(repository, client, processor);
        long[] samples = new long[9];
        for (int round = -5; round < samples.length; round++) {
            Arrays.fill(actual, 0);
            long start = System.nanoTime();
            service.checkPrices();
            long elapsed = System.nanoTime() - start;
            if (round >= 0) samples[round] = elapsed;
            for (int i = 0; i < count; i++) assertEquals(i % unique + 1, actual[i]);
        }
        Arrays.sort(samples);
        System.out.printf("watches=%d games=%d median=%.3f ms%n", count, unique, samples[4] / 1e6);
    }
}
