package com.dymun.pricealert.game;

import com.dymun.pricealert.external.itad.ItadClient;
import com.dymun.pricealert.external.itad.dto.ItadGameInfoResponse;
import com.dymun.pricealert.external.itad.dto.ItadHistoryResponse;
import com.dymun.pricealert.external.itad.dto.ItadPriceResponse;
import com.dymun.pricealert.external.itad.dto.ItadSearchResponse;
import com.dymun.pricealert.external.itad.dto.ItadDealsResponse;
import com.dymun.pricealert.global.config.CacheConfig;
import com.dymun.pricealert.global.exception.BadRequestException;
import com.dymun.pricealert.global.exception.ExternalApiException;
import com.dymun.pricealert.global.exception.NotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

// 게임(Game) 조회를 담당: 자동완성 검색, 상세조회, 할인 목록, 찜하기에 쓸 게임 준비 (게임 저장은 찜할 때 AddWatchProcessor가 함)
@Slf4j
@Service
@RequiredArgsConstructor
public class GameService {

    private final GameRepository gameRepository;
    private final ItadClient itadClient;

    // 게임 준비: itadId로 games 테이블에서 찾고, 없으면 제목/이미지를 클라이언트 값이 아니라 ITAD info API로 서버가 직접 확인해서 Game 객체를 만든다
    // 주의: 이 메서드가 새로 만든 Game은 DB에 저장하지 않는다(id가 null). 찜 저장과 한 번에 저장하려고, 저장은 AddWatchProcessor가 한다.
    // 이미 저장된 게임이면 ITAD를 호출하지 않고 그대로 반환 (id가 있음)
    // 외부 API를 호출할 수 있는 메서드라 트랜잭션을 걸지 않음. 찜하기(WatchlistService)에서도 부르므로 public
    public Game prepareGame(String itadIdStr) {
        UUID itadId = parseItadId(itadIdStr);

        return gameRepository.findByItadId(itadId)
                .orElseGet(() -> {
                    ItadGameInfoResponse info = itadClient.info(itadId.toString())
                            .orElseThrow(() -> new NotFoundException("해당 게임을 찾을 수 없습니다"));

                    // 검색은 game 타입만 보여주지만, id를 직접 보내면 dlc/package도 저장될 수 있어 서버에서 한 번 더 확인
                    if (!"game".equals(info.getType())) {
                        throw new BadRequestException("게임만 지원합니다");
                    }

                    // 이미지 정보(assets)가 비어 있을 수 있음 (이미지 컬럼은 nullable)
                    ItadGameInfoResponse.Assets assets = info.getAssets();
                    String boxart = assets != null ? assets.getBoxart() : null;
                    String banner400 = assets != null ? assets.getBanner400() : null;

                    return new Game(itadId, info.getTitle(), boxart, banner400);   // 저장하지 않음
                });
    }

    // itadId 문자열을 UUID로 변환: 형식이 틀리거나 비어 있으면 사용자에게 보여줄 메시지로 예외 발생
    private UUID parseItadId(String itadIdStr) {
        if (itadIdStr == null) {
            throw new BadRequestException("게임 ID가 필요합니다");
        }
        try {
            return UUID.fromString(itadIdStr);
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("올바른 게임 ID가 아닙니다");
        }
    }


    // 게임 검색 (자동완성): ITAD search 결과 중 game 타입만 반환 (dlc, package 등 제외)
    public List<GameSearchResponse> search(String title) {
        List<GameSearchResponse> games = new ArrayList<>();
        for (ItadSearchResponse result : searchGames(title)) {
            games.add(GameSearchResponse.from(result));
        }
        return games;
    }

    // ITAD 검색 결과 중 game 타입만 (dlc, package 등 제외)
    private List<ItadSearchResponse> searchGames(String title) {
        List<ItadSearchResponse> games = new ArrayList<>();
        for (ItadSearchResponse result : itadClient.search(title)) {
            if ("game".equals(result.getType())) {
                games.add(result);
            }
        }
        return games;
    }

    // 게임 목록 조회: type이 game인 것만 걸러서 반환
    // sort: "discount"(할인율 높은 순) 또는 "price"(낮은 가격 순), null이면 기본 정렬 / tag: 장르 태그, null이면 전체
    // keyword: 제목 검색어, null이면 전체 / onSale: true면 할인 중인 게임만, false면 할인 안 하는 게임도 포함
    // 결과를 캐시에 저장: 같은 offset, limit, sort, tag 요청은 5분 동안 ITAD를 호출하지 않고 저장된 값을 반환 (예외가 나면 저장되지 않음)
    @Cacheable(CacheConfig.DEALS_CACHE)
    public GameListResponse getDeals(int offset, int limit, String sort, String tag, String keyword, boolean onSale) {
        ItadDealsResponse dealsResponse = itadClient.deals(offset, limit, toItadSort(sort), tag, keyword, !onSale);

        List<GameListResponse.GameListItem> games = new ArrayList<>();
        for (ItadDealsResponse.ItadDealsResult result : dealsResponse.getList()) {
            if ("game".equals(result.getType())) {
                games.add(GameListResponse.GameListItem.from(result));
            }
        }

        return new GameListResponse(games, dealsResponse.getNextOffset(), dealsResponse.getHasMore());
    }

    // 우리 API의 정렬 값을 ITAD 정렬 값으로 변환 (ITAD 표기가 외부에 드러나지 않게 하고, 허용하는 값을 여기서 한정)
    private String toItadSort(String sort) {
        if (sort == null) {
            return null;
        }
        return switch (sort) {
            case "discount" -> "-cut";
            case "price" -> "price";
            case "latest" -> "-release-date"; // 새로 출시된 순 (ITAD 사이트 "Release date" 정렬의 주소 값)
            case "popular" -> "rank"; // ITAD 사이트의 "Most popular" 정렬이 주소에 쓰는 값 (공식 문서에는 값 목록이 없어 사이트 주소로 확인)
            default -> throw new BadRequestException("지원하지 않는 정렬입니다");
        };
    }



    // 스팀 현재가 조회: 스팀에서 팔지 않거나 가격이 없으면 null
    // 찜 목록에 가격을 바로 보여주려는 부가 정보라서, ITAD 호출이 실패해도 예외를 던지지 않고 null을 반환 (가격 확인 배치가 나중에 채움)
    // 외부 호출이므로 트랜잭션 밖에서 불러야 함
    public Integer findCurrentPrice(String itadId) {
        try {
            List<ItadPriceResponse> results = itadClient.prices(List.of(itadId));
            if (results.isEmpty()) {
                return null;
            }
            ItadPriceResponse.Deal steamDeal = results.get(0).getSteamDeal();
            return steamDeal != null ? steamDeal.getPrice().getAmountInt() : null;
        } catch (ExternalApiException | RestClientException e) {
            log.warn("현재가 조회 실패 - itadId={}", itadId, e);
            return null;
        }
    }

    // 게임 상세조회: 현재가 + 역대 최저가 + 가격 추이를 ITAD에서 가져와서 응답으로 조립
    // 찜하기 전의 게임도 볼 수 있어야 하므로 itadId로 조회: DB에 있으면 저장된 제목/이미지를 쓰고, 없으면 ITAD에서 가져옴 (저장은 하지 않음)
    // 결과를 캐시에 저장: 같은 itadId 요청은 5분 동안 ITAD를 호출하지 않고 저장된 값을 반환 (예외가 나면 저장되지 않음)
    @Cacheable(CacheConfig.GAME_DETAIL_CACHE)
    public GameDetailResponse getGameDetail(String itadIdStr) {
        Game game = prepareGame(itadIdStr);

        String itadId = game.getItadId().toString();

        List<ItadPriceResponse> priceResults = itadClient.prices(List.of(itadId));
        List<ItadHistoryResponse> historyResults = itadClient.history(itadId);

        if (priceResults.isEmpty()) {
            throw new NotFoundException("ITAD에서 가격 정보를 찾을 수 없습니다.");
        }

        ItadPriceResponse priceResult = priceResults.get(0); // 상세화면에선 itadId 하나만 가져오니까 첫번째값만 있어서 0으로 가져옴
        ItadPriceResponse.Deal steamDeal = priceResult.getSteamDeal();

        Integer currentPrice = null;
        Integer discountRate = null;
        String saleEndsAt = null;
        String flag = null;

        if (steamDeal != null) {
            currentPrice = steamDeal.getPrice().getAmountInt();
            discountRate = steamDeal.getCut();
            saleEndsAt = steamDeal.getExpiry();
            flag = steamDeal.getFlag();
        }

        List<GameDetailResponse.PriceHistoryItem> priceHistory = new ArrayList<>();
        for (ItadHistoryResponse history : historyResults) {
            priceHistory.add(GameDetailResponse.PriceHistoryItem.from(history));
        }

        return new GameDetailResponse(
                itadId,
                game.getTitle(),
                game.getBoxArtUrl(),
                game.getBannerUrl(),
                currentPrice,
                discountRate,
                saleEndsAt,
                flag,
                GameDetailResponse.HistoryLow.from(priceResult.getHistoryLow()),
                priceHistory
        );
    }

}
