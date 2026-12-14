package com.dymun.pricealert.external.itad;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

// ITAD로 실제로 나가는 요청 주소가 의도대로 만들어지는지 확인 (가짜 서버로 요청만 받아 봄, 외부 호출 없음)
class ItadClientTest {

    private MockRestServiceServer server;
    private ItadClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://itad.test");
        server = MockRestServiceServer.bindTo(builder).build();
        client = new ItadClient(builder.build());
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
