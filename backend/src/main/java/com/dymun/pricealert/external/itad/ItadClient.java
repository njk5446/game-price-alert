package com.dymun.pricealert.external.itad;

import com.dymun.pricealert.external.itad.dto.ItadHistoryResponse;
import com.dymun.pricealert.external.itad.dto.ItadPriceResponse;
import com.dymun.pricealert.external.itad.dto.ItadDealsResponse;
import com.dymun.pricealert.external.itad.dto.ItadGameInfoResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.ParameterizedTypeReference;
import tools.jackson.databind.json.JsonMapper;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

// ITAD API 호출하는 클라이언트
@Slf4j
@Component
public class ItadClient {

    private static final JsonMapper JSON = JsonMapper.builder().build(); // 필터를 JSON 문자열로 만들 때 사용

    private final RestClient restClient;

    // 최초 요청을 포함한 최대 시도 횟수
    private static final int MAX_ATTEMPTS = 3;
    private static final long DEFAULT_RETRY_SECONDS = 5;
    private static final long MAX_RETRY_WAIT_SECONDS = 10;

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
        return fetchPrices(gameIds, false);
    }

    public List<ItadPriceResponse> pricesForBatch(List<String> gameIds) {
        return fetchPrices(gameIds, true);
    }

    private List<ItadPriceResponse> fetchPrices(List<String> gameIds, boolean allowPartialResults) {
        List<ItadPriceResponse> allResults = new ArrayList<>();

        for (int i = 0; i < gameIds.size(); i += PRICE_CHUNK_SIZE) {
            int end = Math.min(i + PRICE_CHUNK_SIZE, gameIds.size());
            List<String> chunk = gameIds.subList(i, end);
            try {
                allResults.addAll(requestPricesWithRetry(chunk));
            } catch (HttpClientErrorException.TooManyRequests e) {
                if (!allowPartialResults || allResults.isEmpty()) {
                    throw new ItadApiException("ITAD 요청 제한으로 가격 조회를 중단했습니다", e);
                }
                log.warn("ITAD 429로 추가 요청 중단 - 전체 ID {}개, 확보한 응답 {}개, 실패한 묶음의 ID {}개, 미요청 {}개",
                        gameIds.size(), allResults.size(), chunk.size(), gameIds.size() - end);
                break;
            }
        }

        return allResults;
    }

    private static final String HISTORY_SINCE = "2000-01-01T00:00:00Z"; // 스팀 이전 시점: 사실상 "처음부터 전부"

    // 스팀 가격 이력 조회 (게임 상세 화면의 가격 추이 그래프용)
    // since를 보내지 않으면 ITAD가 최근 3개월만 주므로, 화면의 "1년"과 "전체" 기간이 실제로 나오도록 아주 오래전부터 요청함
    public List<ItadHistoryResponse> history(String itadId) {
        return restClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/games/history/v2")
                        .queryParam("id", itadId)
                        .queryParam("country", "KR")
                        .queryParam("shops", 61)
                        .queryParam("since", HISTORY_SINCE)
                        .build())
                .retrieve()
                .body(new ParameterizedTypeReference<List<ItadHistoryResponse>>() {});
    }

    // 게임 목록 조회(둘러보기와 제목 검색 화면용, offset 기반 페이지네이션)
    // sort: ITAD 정렬 값 (예: "-cut" 할인율 높은 순, "price" 낮은 가격 순), null이면 ITAD 기본 정렬
    // tag: 이 태그(장르)를 가진 게임만, null이면 전체
    // keyword: 제목에 이 말이 들어간 게임만, null이면 전체 (ITAD 사이트의 "Search in deals"와 같은 filter.search)
    // includeNonDeals: true면 할인 중이 아닌 게임도 포함 (ITAD의 nondeals 옵션)
    // GET으로 보내는 이유: filter.search는 GET의 filter 파라미터로 보냈을 때 동작함을 직접 확인함 (POST 본문에서는 무시됐음)
    // filter는 JSON 문자열로 보내야 하므로 Jackson으로 만들고, URL에는 {filter} 자리표시자로 넣어서 값이 안전하게 인코딩되게 함
    // (사용자가 보낸 태그와 검색어를 문자열에 직접 이어 붙이면 JSON이 깨지거나 필터가 바뀔 수 있음)
    private static final String RELEASE_DATE_DESC = "-release-date"; // ITAD 사이트 "Release date" 정렬의 주소 값 (새로 출시된 순)

    public ItadDealsResponse deals(int offset, int limit, String sort, String tag, String keyword, boolean includeNonDeals) {
        Map<String, Object> filter = new LinkedHashMap<>();
        filter.put("type", List.of(1)); // 1 = 게임 (dlc, 번들 등 제외)
        if (tag != null) {
            filter.put("tags", List.of(tag));
        }
        if (keyword != null) {
            filter.put("search", keyword);
        }
        // 최신순(출시일 내림차순)은 아직 출시되지 않은 "Coming Soon" 게임이 맨 앞에 오므로, 예약 구매(pre-order) 게임은 뺌
        if (RELEASE_DATE_DESC.equals(sort)) {
            filter.put("notPreOrder", true);
        }
        String filterJson = JSON.writeValueAsString(filter);

        return restClient.get()
                .uri(uriBuilder -> {
                    uriBuilder.path("/deals/v2")
                            .queryParam("country", "KR")
                            .queryParam("offset", offset)
                            .queryParam("limit", limit)
                            .queryParam("shops", 61) // 61 = 스팀
                            .queryParam("filter", "{filter}");
                    if (includeNonDeals) {
                        uriBuilder.queryParam("nondeals", true);
                    }
                    if (sort != null) {
                        uriBuilder.queryParam("sort", "{sort}");
                    }
                    Map<String, Object> vars = new LinkedHashMap<>();
                    vars.put("filter", filterJson);
                    vars.put("sort", sort);
                    return uriBuilder.build(vars);
                })
                .retrieve()
                .body(ItadDealsResponse.class);
    }

    // 게임 ID 200개 이하로 이루어진 chunk 하나의 가격을 ITAD 가격 조회 API로 실제 요청
    // 429가 반복되면 호출자가 부분 결과 사용 여부를 결정한다.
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
                if (attempt >= MAX_ATTEMPTS) {
                    throw e;
                }
                String header = e.getResponseHeaders() == null ? null : e.getResponseHeaders().getFirst("Retry-After");
                long waitSeconds = parseRetryAfterSeconds(header);
                // 대기 시간을 임의로 줄여 ITAD가 지정한 시점보다 일찍 요청하지 않는다.
                if (waitSeconds > MAX_RETRY_WAIT_SECONDS) {
                    throw e;
                }
                try {
                    Thread.sleep(waitSeconds * 1000);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw e;
                }
            }
        }
    }

    // 초 단위 값만 사용하고, 헤더가 없거나 숫자가 아니면 5초 기다린다.
    static long parseRetryAfterSeconds(String header) {
        if (header == null || !header.trim().matches("[0-9]+")) {
            return DEFAULT_RETRY_SECONDS;
        }
        try {
            return Long.parseLong(header.trim());
        } catch (NumberFormatException overflow) {
            return Long.MAX_VALUE; // 숫자가 너무 크면 대기 한도 초과로 처리
        }
    }

}
