package com.dymun.pricealert.external.itad;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

// 외부 호출 없이 ITAD 요청 구성과 응답 역직렬화를 검증한다.
class ItadClientTest {

    private MockRestServiceServer server;
    private ItadClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://itad.test");
        server = MockRestServiceServer.bindTo(builder).build();
        client = new ItadClient(builder.build());
    }

    @Test
    void 재시도_대기_시간을_초_단위로_읽는다() {
        assertThat(ItadClient.parseRetryAfterSeconds(" 10 ")).isEqualTo(10);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "invalid", "-1", "1.5", "Wed, 21 Oct 2026 07:28:00 GMT"})
    void 재시도_헤더가_없거나_유효하지_않으면_기본_5초를_사용한다(String header) {
        assertThat(ItadClient.parseRetryAfterSeconds(header)).isEqualTo(5);
    }

    @ParameterizedTest
    @ValueSource(strings = {"11", "9999999999999999999999999"})
    void 대기_한도를_넘으면_재요청하지_않고_기존_배치_결과를_반환한다(String header) {
        var ids = IntStream.range(0, 401).mapToObj(Integer::toString).toList();
        expectPrice("0");
        expectRetryAfter(header);

        assertThat(client.pricesForBatch(ids)).extracting("id").containsExactly("0");
        server.verify();
    }

    @Test
    void 대기_한도를_넘으면_일반_조회는_실패한다() {
        expectRetryAfter("11");
        assertThatThrownBy(() -> client.prices(List.of("0"))).isInstanceOf(ItadApiException.class);
        server.verify();
    }

    @Test
    void 배치에서_429가_계속되면_앞선_결과만_반환하고_다음_묶음을_요청하지_않는다() {
        var ids = IntStream.range(0, 650).mapToObj(Integer::toString).toList();
        expectPrice("0");
        expectPrice("200");
        expectRateLimit(3);

        var results = client.pricesForBatch(ids);

        assertThat(results).extracting("id").containsExactly("0", "200");
        server.verify();
    }

    @Test
    void 첫_묶음부터_429가_계속되면_배치가_실패한다() {
        expectRateLimit(3);
        assertThatThrownBy(() -> client.pricesForBatch(List.of("0")))
                .isInstanceOf(ItadApiException.class);
        server.verify();
    }

    @Test
    void 일반_조회는_429가_계속되면_부분_결과를_반환하지_않는다() {
        var ids = IntStream.range(0, 201).mapToObj(Integer::toString).toList();
        expectPrice("0");
        expectRateLimit(3);
        assertThatThrownBy(() -> client.prices(ids)).isInstanceOf(ItadApiException.class);
        server.verify();
    }

    @Test
    void 재시도가_성공하면_다음_묶음도_조회한다() {
        var ids = IntStream.range(0, 201).mapToObj(Integer::toString).toList();
        expectRateLimit(2);
        expectPrice("0");
        expectPrice("200");
        assertThat(client.pricesForBatch(ids)).extracting("id").containsExactly("0", "200");
        server.verify();
    }

    private void expectPrice(String id) {
        server.expect(method(HttpMethod.POST))
                .andRespond(withSuccess("[{\"id\":\"" + id + "\"}]", MediaType.APPLICATION_JSON));
    }

    private void expectRateLimit(int attempts) {
        for (int i = 0; i < attempts; i++) {
            expectRetryAfter("0");
        }
    }

    private void expectRetryAfter(String header) {
        server.expect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).header("Retry-After", header));
    }

    @Test
    void 게임_상세_이미지가_빈_배열이면_이미지만_null로_처리한다() {
        String id = "018d937f-590c-728b-ac35-38bcff85f086";
        server.expect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {"id":"%s","title":"Elden Ring","type":"game","assets":[]}
                        """.formatted(id), MediaType.APPLICATION_JSON));

        var info = client.info(id).orElseThrow();

        assertThat(info.getId()).isEqualTo(id);
        assertThat(info.getTitle()).isEqualTo("Elden Ring");
        assertThat(info.getAssets()).isNull();
        server.verify();
    }

    @Test
    void 게임_상세_이미지_객체는_기존대로_읽는다() {
        server.expect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {"assets":{"boxart":"cover.jpg","banner400":"banner.jpg"}}
                        """, MediaType.APPLICATION_JSON));

        var assets = client.info("game-id").orElseThrow().getAssets();
        assertThat(assets.getBoxart()).isEqualTo("cover.jpg");
        assertThat(assets.getBanner400()).isEqualTo("banner.jpg");
        server.verify();
    }

    @Test
    void 게임_상세_이미지가_비어있지_않은_배열이면_오류를_숨기지_않는다() {
        server.expect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {"assets":[{"boxart":"cover.jpg"}]}
                        """, MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.info("game-id"))
                .isInstanceOf(RestClientException.class)
                .hasRootCauseInstanceOf(tools.jackson.databind.exc.MismatchedInputException.class);
        server.verify();
    }

    // 목록에서 한 게임만 이미지가 []로 와도 페이지 전체가 실패하면 안 됨
    @Test
    void 할인_목록_중_한_게임의_이미지가_빈_배열이어도_목록_전체를_읽는다() {
        server.expect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {"nextOffset":2,"hasMore":true,"list":[
                          {"id":"a","title":"Elden Ring","type":"game","assets":[]},
                          {"id":"b","title":"Hades","type":"game","assets":{"boxart":"cover.jpg","banner400":"banner.jpg"}}
                        ]}
                        """, MediaType.APPLICATION_JSON));

        var list = client.deals(0, 20, null, null, null, false).getList();

        assertThat(list).hasSize(2);
        assertThat(list.get(0).getAssets()).isNull();
        assertThat(list.get(1).getAssets().getBoxart()).isEqualTo("cover.jpg");
        server.verify();
    }

    @Test
    void 할인_목록_이미지가_비어있지_않은_배열이면_오류를_숨기지_않는다() {
        server.expect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {"list":[{"id":"a","assets":[{"boxart":"cover.jpg"}]}]}
                        """, MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.deals(0, 20, null, null, null, false))
                .isInstanceOf(RestClientException.class)
                .hasRootCauseInstanceOf(tools.jackson.databind.exc.MismatchedInputException.class);
        server.verify();
    }

    private URI captureDealsRequest(String sort, String tag, String keyword, boolean includeNonDeals) {
        URI[] captured = new URI[1];
        server.expect(request -> captured[0] = request.getURI()) // 요청 주소를 붙잡아 둠
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"nextOffset\":0,\"hasMore\":false,\"list\":[]}", MediaType.APPLICATION_JSON));
        client.deals(0, 20, sort, tag, keyword, includeNonDeals);
        server.verify();
        return captured[0];
    }

    private String decodedQuery(URI uri) {
        return URLDecoder.decode(uri.getRawQuery(), StandardCharsets.UTF_8);
    }

    @Test
    void 제목_검색어는_filter의_search로_보낸다() {
        URI uri = captureDealsRequest(null, null, "hades", true);

        assertThat(uri.getPath()).isEqualTo("/deals/v2");
        assertThat(decodedQuery(uri)).contains("filter={\"type\":[1],\"search\":\"hades\"}");
        assertThat(decodedQuery(uri)).contains("nondeals=true");
        assertThat(decodedQuery(uri)).contains("shops=61");
    }

    @Test
    void 장르와_정렬을_함께_보낸다() {
        URI uri = captureDealsRequest("-cut", "RPG", null, false);

        assertThat(decodedQuery(uri)).contains("filter={\"type\":[1],\"tags\":[\"RPG\"]}");
        assertThat(decodedQuery(uri)).contains("sort=-cut");
        assertThat(decodedQuery(uri)).doesNotContain("nondeals"); // 할인 중만 보기는 기본값이라 보내지 않음
    }

    // 따옴표 같은 특수문자가 들어와도 JSON이 깨지거나 다른 필터로 바뀌면 안 됨
    @Test
    void 검색어에_따옴표가_있어도_필터가_바뀌지_않는다() {
        URI uri = captureDealsRequest(null, null, "a\",\"tags\":[\"x", true);

        assertThat(decodedQuery(uri)).contains("\"search\":\"a\\\",\\\"tags\\\":[\\\"x\"");
        assertThat(decodedQuery(uri)).doesNotContain("\"tags\":[\"x\"]");
    }

    @Test
    void 최신순은_출시_예정_게임을_빼는_조건을_함께_보낸다() {
        URI uri = captureDealsRequest("-release-date", null, null, false);

        assertThat(decodedQuery(uri)).contains("sort=-release-date");
        assertThat(decodedQuery(uri)).contains("\"notPreOrder\":true");
    }

    @Test
    void 다른_정렬에는_출시_예정_제외_조건을_넣지_않는다() {
        URI uri = captureDealsRequest("-cut", null, null, false);

        assertThat(decodedQuery(uri)).doesNotContain("notPreOrder");
    }

    // since가 없으면 ITAD가 최근 3개월만 돌려줘서 상세 화면의 1년, 전체 그래프가 3개월로 보임
    @Test
    void 가격_이력은_처음부터_전부_요청한다() {
        URI[] captured = new URI[1];
        server.expect(request -> captured[0] = request.getURI())
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        client.history("game-id");

        server.verify();
        assertThat(captured[0].getPath()).isEqualTo("/games/history/v2");
        assertThat(decodedQuery(captured[0])).contains("since=2000-01-01T00:00:00Z");
    }

    @Test
    void 정렬을_정하지_않으면_sort를_보내지_않는다() {
        URI uri = captureDealsRequest(null, null, null, false);

        assertThat(decodedQuery(uri)).doesNotContain("sort=");
    }
}
