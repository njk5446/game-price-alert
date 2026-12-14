package com.dymun.pricealert.external.itad;

import com.dymun.pricealert.external.itad.dto.ItadHistoryResponse;
import com.dymun.pricealert.external.itad.dto.ItadPriceResponse;
import com.dymun.pricealert.external.itad.dto.ItadSearchResponse;
import com.dymun.pricealert.external.itad.dto.ItadDealsResponse;
import com.dymun.pricealert.external.itad.dto.ItadGameInfoResponse;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

// ITAD API 호출하는 클라이언트
@Component
public class ItadClient {

    private final RestClient restClient;

    // API 호출 최대 재시도 횟수
    private static final int MAX_RETRY_COUNT = 3;

    // ITAD 가격 조회 API는 요청 1회당 게임 ID를 최대 200개까지만 받음 (ITAD API 쪽에서 명시한 제약)
    private static final int PRICE_CHUNK_SIZE = 200;

    // RestClient(주소, API 키 헤더, 타임아웃 등 설정)는 ItadClientConfig에서 만들어 주입받음
    public ItadClient(RestClient itadRestClient) {
        this.restClient = itadRestClient;
    }

    // itadId로 게임 기본 정보(제목, 이미지) 조회 (찜하기, 상세조회에서 클라이언트 값을 믿지 않고 서버가 직접 확인)
    // ITAD가 해당 id의 게임을 모르면 404가 오므로, 그 경우 빈 Optional을 반환 (그 외 오류는 그대로 예외)
    public Optional<ItadGameInfoResponse> info(String itadId) {
        try {
            ItadGameInfoResponse body = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/games/info/v2")
                            .queryParam("id", itadId)
                            .build())
                    .retrieve()
                    .body(ItadGameInfoResponse.class);
            return Optional.ofNullable(body);
        } catch (HttpClientErrorException.NotFound e) {
            return Optional.empty();
        }
    }

    // 게임 제목으로 검색 (자동완성, 영어만 지원, 부분 검색 가능)
    public List<ItadSearchResponse> search(String title) {
        return restClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/games/search/v1")
                        .queryParam("title", title)
                        .build())
                .retrieve()
                .body(new ParameterizedTypeReference<List<ItadSearchResponse>>() {});

    }

    /*
    요청:
    [
        "018d937f-012f-73b8-ab2c-898516969e6a",   ← 첫 번째 게임
        "01849782-1017-7389-8de4-c97c587fd7e3"    ← 두 번째 게임
    ]

    응답:
    [
        { "id": "018d937f-012f-73b8-ab2c-898516969e6a", ... },  ← 첫 번째 게임의 가격
        { "id": "01849782-1017-7389-8de4-c97c587fd7e3", ... }   ← 두 번째 게임의 가격
    ]
     */
    // 찜한 게임들의 현재 가격을 ITAD에서 조회 (내 찜 목록 현재가 표시, 배치의 목표가 비교에 사용)
    // gameIds가 200개를 넘으면 200개씩 잘라서 가격 조회 요청을 여러 번 나눠 보내고, 결과를 합쳐서 반환
    public List<ItadPriceResponse> prices(List<String> gameIds) {
        List<ItadPriceResponse> allResults = new ArrayList<>();

        for (int i = 0; i < gameIds.size(); i += PRICE_CHUNK_SIZE) {
            int end = Math.min(i + PRICE_CHUNK_SIZE, gameIds.size());
            List<String> chunk = gameIds.subList(i, end);
            allResults.addAll(requestPricesWithRetry(chunk));
        }

        return allResults;
    }

    // 스팀 가격 이력(최근 3개월) 조회 (게임 상세 화면의 가격 추이 그래프용)
    public List<ItadHistoryResponse> history(String itadId) {
        return restClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/games/history/v2")
                        .queryParam("id", itadId)
                        .queryParam("country", "KR")
                        .queryParam("shops", 61)
                        .build())
                .retrieve()
                .body(new ParameterizedTypeReference<List<ItadHistoryResponse>>() {});
    }

    // 현재 할인 중인 게임 목록 조회(전체 게임 둘러보기 화면용, offset 기반 페이지네이션)
    // sort: ITAD 정렬 값 (예: "-cut" 할인율 높은 순, "price" 낮은 가격 순), null이면 ITAD 기본 정렬
    // tag: 이 태그(장르)를 가진 게임만, null이면 전체
    // 요청을 JSON 본문(POST)으로 보냄: 사용자가 보낸 태그 값을 URL이나 JSON 문자열에 직접 끼워 넣지 않아도 되어서 안전함
    public ItadDealsResponse deals(int offset, int limit, String sort, String tag) {
        Map<String, Object> filter = new LinkedHashMap<>();
        filter.put("type", List.of(1)); // 1 = 게임 (dlc, 번들 등 제외)
        if (tag != null) {
            filter.put("tags", List.of(tag));
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("country", "KR");
        body.put("offset", offset);
        body.put("limit", limit);
        body.put("shops", List.of(61)); // 61 = 스팀
        body.put("filter", filter);
        if (sort != null) {
            body.put("sort", sort);
        }

        return restClient.post()
                .uri("/deals/v2")
                .body(body)
                .retrieve()
                .body(ItadDealsResponse.class);
    }

    // 게임 ID 200개 이하로 이루어진 chunk 하나의 가격을 ITAD 가격 조회 API로 실제 요청
    // 429가 오면 Retry-After만큼 기다렸다가 재시도, MAX_RETRY_COUNT만큼 계속 실패하면 포기하고 예외 발생
    private List<ItadPriceResponse> requestPricesWithRetry(List<String> chunk) {
        int attempt = 0;

        while (true) {
            try {
                return restClient.post()
                        .uri(uriBuilder -> uriBuilder
                                .path("/games/prices/v3")
                                .queryParam("country", "KR")
                                .queryParam("shops", 61)
                                .build())
                        .body(chunk)
                        .retrieve()
                        .body(new ParameterizedTypeReference<List<ItadPriceResponse>>() {});
            } catch (HttpClientErrorException.TooManyRequests e) {
                attempt++;
                if (attempt >= MAX_RETRY_COUNT) {
                    throw new ItadApiException("가격 조회 재시도 횟수를 초과했습니다", e);
                }
                long waitSeconds = parseRetryAfterSeconds(e);
                sleep(waitSeconds);
            }
        }
    }

    // 429 응답에 담긴 Retry-After 헤더(가격 조회를 몇 초 후에 재시도하면 되는지) 값을 읽어서 숫자로 변환, 헤더가 없으면 기본값 5초
    private long parseRetryAfterSeconds(HttpClientErrorException.TooManyRequests e) {
        String retryAfter = e.getResponseHeaders() != null
                ? e.getResponseHeaders().getFirst("Retry-After")
                : null;
        if (retryAfter == null) {
            return 5;
        }
        return Long.parseLong(retryAfter);
    }

    // 가격 조회 재시도 전 대기하기 위한 Thread.sleep() 헬퍼
    private void sleep(long seconds) {
        try {
            Thread.sleep(seconds * 1000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

}
