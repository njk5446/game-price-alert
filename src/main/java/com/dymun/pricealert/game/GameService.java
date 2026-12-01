package com.dymun.pricealert.game;

import com.dymun.pricealert.external.itad.ItadClient;
import com.dymun.pricealert.external.itad.dto.ItadGameInfoResponse;
import com.dymun.pricealert.external.itad.dto.ItadHistoryResponse;
import com.dymun.pricealert.external.itad.dto.ItadLookupResponse;
import com.dymun.pricealert.external.itad.dto.ItadPriceResponse;
import com.dymun.pricealert.external.itad.dto.ItadSearchResponse;
import com.dymun.pricealert.external.itad.dto.ItadDealsResponse;
import com.dymun.pricealert.global.exception.BadRequestException;
import com.dymun.pricealert.global.exception.NotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// 게임(Game) 조회/등록을 담당: 스팀 링크/검색 경로로 games 테이블에 등록하고, 자동완성 검색 결과를 제공
@Service
@RequiredArgsConstructor
public class GameService {

    private final GameRepository gameRepository;
    private final ItadClient itadClient;

    // 게임 등록(steam 경로): games 테이블에 없으면 ITAD lookup으로 조회 후 저장
    private Game findOrCreateBySteamAppid(Integer steamAppid) {
        return gameRepository.findBySteamAppid(steamAppid)
                .orElseGet(() -> {
                    ItadLookupResponse response = itadClient.lookup(steamAppid);

                    if (!response.isFound()) {
                        throw new NotFoundException("해당 게임을 찾을 수 없습니다");
                    }

                    UUID itadId = UUID.fromString(response.getGame().getId());

                    // itad_id로 한번 더 확인 (검색 경로로 이미 등록된 게임일 수 있다)
                    return gameRepository.findByItadId(itadId)
                            .orElseGet(() -> {
                                // 이미지 정보(assets)가 비어 있을 수 있음 (이미지 컬럼은 nullable)
                                ItadLookupResponse.Assets assets = response.getGame().getAssets();
                                String boxart = assets != null ? assets.getBoxart() : null;
                                String banner400 = assets != null ? assets.getBanner400() : null;

                                Game newGame = new Game(
                                        itadId,
                                        steamAppid,
                                        response.getGame().getTitle(),
                                        boxart,
                                        banner400
                                );
                                return gameRepository.save(newGame);
                            });
                });
    }

    // 게임 등록(검색 경로): itadId만 받고, 제목/이미지는 클라이언트 값이 아니라 ITAD info API로 서버가 직접 확인해서 저장
    // 이미 등록된 게임이면 ITAD를 호출하지 않고 그대로 반환
    public GameResponse registerFromSearchResult(String itadIdStr) {
        UUID itadId = parseItadId(itadIdStr);

        Game game = gameRepository.findByItadId(itadId)
                .orElseGet(() -> {
                    ItadGameInfoResponse info = itadClient.info(itadId.toString())
                            .orElseThrow(() -> new NotFoundException("해당 게임을 찾을 수 없습니다"));

                    // 검색은 game 타입만 보여주지만, id를 직접 보내면 dlc/package도 등록될 수 있어 서버에서 한 번 더 확인
                    if (!"game".equals(info.getType())) {
                        throw new BadRequestException("게임만 등록할 수 있습니다");
                    }

                    // 이미지 정보(assets)가 비어 있을 수 있음 (이미지 컬럼은 nullable)
                    ItadGameInfoResponse.Assets assets = info.getAssets();
                    String boxart = assets != null ? assets.getBoxart() : null;
                    String banner400 = assets != null ? assets.getBanner400() : null;

                    Game newGame = new Game(itadId, null, info.getTitle(), boxart, banner400);
                    return gameRepository.save(newGame);
                });

        return GameResponse.from(game);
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
        for (ItadSearchResponse result : itadClient.search(title)) {
            if ("game".equals(result.getType())) {
                games.add(GameSearchResponse.from(result));
            }
        }
        return games;
    }

    // 게임 등록(스팀 링크 경로): 링크에서 appid를 뽑아 등록하고 응답으로 반환
    public GameResponse registerBySteamUrl(String steamUrl) {
        Integer appid = extractAppId(steamUrl);
        return GameResponse.from(findOrCreateBySteamAppid(appid));
    }

    // 스팀 링크에서 appid 추출 (예: .../app/413150/... -> 413150)
    private Integer extractAppId(String steamUrl) {
        Pattern pattern = Pattern.compile("/app/(\\d+)");
        Matcher matcher = pattern.matcher(steamUrl);

        if (matcher.find()) {
            return Integer.parseInt(matcher.group(1));
        }
        throw new BadRequestException("올바른 게임 링크가 아닙니다.");
    }

    // 게임 목록 조회: type이 game인 것만 걸러서 반환
    public GameListResponse getDeals(int offset, int limit) {
        ItadDealsResponse dealsResponse = itadClient.deals(offset, limit);

        List<GameListResponse.GameListItem> games = new ArrayList<>();
        for (ItadDealsResponse.ItadDealsResult result : dealsResponse.getList()) {
            if ("game".equals(result.getType())) {
                games.add(GameListResponse.GameListItem.from(result));
            }
        }

        return new GameListResponse(games, dealsResponse.getNextOffset(), dealsResponse.getHasMore());
    }



    // 게임 상세조회: 현재가 + 역대 최저가 + 가격 추이를 ITAD에서 가져와서 응답으로 조립
    public GameDetailResponse getGameDetail(Long gameId) {
        Game game = gameRepository.findById(gameId)
                .orElseThrow(() -> new NotFoundException("게임을 찾을 수 없습니다."));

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
                game.getTitle(),
                game.getBoxArtUrl(),
                currentPrice,
                discountRate,
                saleEndsAt,
                flag,
                GameDetailResponse.HistoryLow.from(priceResult.getHistoryLow()),
                priceHistory
        );
    }

}
