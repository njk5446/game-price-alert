package com.dymun.pricealert.game.service;

import com.dymun.pricealert.game.repository.GameRepository;
import com.dymun.pricealert.game.dto.GameListResponse;
import com.dymun.pricealert.external.itad.ItadClient;
import com.dymun.pricealert.external.itad.dto.ItadDealsResponse;
import com.dymun.pricealert.global.exception.BadRequestException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GameServiceTest {

    @Mock
    GameRepository gameRepository;

    @Mock
    ItadClient itadClient;

    @InjectMocks
    GameService gameService;

    // ITAD 응답 한 건 (type만 정하고 나머지는 비어 있는 상태)
    private ItadDealsResponse.ItadDealsResult result(String type) {
        ItadDealsResponse.ItadDealsResult result = mock(ItadDealsResponse.ItadDealsResult.class);
        when(result.getType()).thenReturn(type);
        return result;
    }

    private ItadDealsResponse response(ItadDealsResponse.ItadDealsResult... results) {
        ItadDealsResponse response = mock(ItadDealsResponse.class);
        when(response.getList()).thenReturn(List.of(results));
        return response;
    }

    @Test
    void 할인율순은_ITAD의_할인율_내림차순_값으로_바꿔서_요청한다() {
        ItadDealsResponse empty = response();
        when(itadClient.deals(0, 20, "-cut", null, null, false)).thenReturn(empty);

        gameService.getDeals(0, 20, "discount", null, null, true);

        verify(itadClient).deals(0, 20, "-cut", null, null, false);
    }

    @Test
    void 낮은가격순은_ITAD의_가격_오름차순_값으로_바꿔서_요청한다() {
        ItadDealsResponse empty = response();
        when(itadClient.deals(0, 20, "price", null, null, false)).thenReturn(empty);

        gameService.getDeals(0, 20, "price", null, null, true);

        verify(itadClient).deals(0, 20, "price", null, null, false);
    }

    @Test
    void 인기순은_ITAD의_인기_순위_값으로_바꿔서_요청한다() {
        ItadDealsResponse empty = response();
        when(itadClient.deals(0, 20, "rank", null, null, false)).thenReturn(empty);

        gameService.getDeals(0, 20, "popular", null, null, true);

        verify(itadClient).deals(0, 20, "rank", null, null, false);
    }

    @Test
    void 최신순은_ITAD의_출시일_내림차순_값으로_바꿔서_요청한다() {
        ItadDealsResponse empty = response();
        when(itadClient.deals(0, 20, "-release-date", null, null, false)).thenReturn(empty);

        gameService.getDeals(0, 20, "latest", null, null, true);

        verify(itadClient).deals(0, 20, "-release-date", null, null, false);
    }

    @Test
    void 정렬을_정하지_않으면_ITAD_기본_정렬을_쓴다() {
        ItadDealsResponse empty = response();
        when(itadClient.deals(0, 20, null, null, null, false)).thenReturn(empty);

        gameService.getDeals(0, 20, null, null, null, true);

        verify(itadClient).deals(0, 20, null, null, null, false);
    }

    @Test
    void 장르_태그는_그대로_ITAD에_전달한다() {
        ItadDealsResponse empty = response();
        when(itadClient.deals(40, 20, null, "RPG", null, false)).thenReturn(empty);

        gameService.getDeals(40, 20, null, "RPG", null, true);

        verify(itadClient).deals(40, 20, null, "RPG", null, false);
    }

    @Test
    void 제목_검색어는_그대로_ITAD에_전달한다() {
        ItadDealsResponse empty = response();
        when(itadClient.deals(0, 20, null, null, "hades", false)).thenReturn(empty);

        gameService.getDeals(0, 20, null, null, "hades", true);

        verify(itadClient).deals(0, 20, null, null, "hades", false);
    }

    // onSale=false는 "할인 안 하는 게임도 포함"이라서 ITAD에는 includeNonDeals=true로 전달
    @Test
    void 할인_중만_보기를_끄면_할인_안_하는_게임도_포함해서_요청한다() {
        ItadDealsResponse empty = response();
        when(itadClient.deals(0, 20, null, null, null, true)).thenReturn(empty);

        gameService.getDeals(0, 20, null, null, null, false);

        verify(itadClient).deals(0, 20, null, null, null, true);
    }

    // 허용하지 않은 값을 그대로 ITAD에 넘기면 우리가 모르는 정렬이 열리므로, ITAD를 부르기 전에 거부
    @Test
    void 지원하지_않는_정렬은_ITAD를_부르지_않고_거부한다() {
        assertThatThrownBy(() -> gameService.getDeals(0, 20, "title", null, null, true))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("정렬", true);

        verify(itadClient, never()).deals(anyInt(), anyInt(), any(), any(), any(), anyBoolean());
    }

    @Test
    void 게임이_아닌_항목은_목록에서_뺀다() {
        ItadDealsResponse.ItadDealsResult game = result("game");
        ItadDealsResponse.ItadDealsResult dlc = result("dlc");
        ItadDealsResponse both = response(game, dlc);
        when(itadClient.deals(0, 20, null, null, null, false)).thenReturn(both);

        GameListResponse list = gameService.getDeals(0, 20, null, null, null, true);

        assertThat(list.getGames()).hasSize(1);
    }
}
