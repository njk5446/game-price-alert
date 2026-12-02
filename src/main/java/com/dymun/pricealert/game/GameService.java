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
import org.springframework.dao.DataIntegrityViolationException;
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
                                return saveOrFindExisting(newGame);
                            });
                });
    }

    // 게임 등록(검색 경로) 응답: 자동완성에서 선택한 게임의 ID로 등록하고 응답으로 반환
    public GameResponse registerFromSearchResult(String itadIdStr) {
        return GameResponse.from(findOrCreateByItadId(itadIdStr));
    }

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

                    return new Game(itadId, null, info.getTitle(), boxart, banner400);   // 저장하지 않음
                });
    }

    // 게임 확보(등록 API용): 준비한 뒤 새 게임이면 바로 저장 (등록 API를 없애는 3단계에서 함께 정리)
    private Game findOrCreateByItadId(String itadIdStr) {
        Game game = prepareGame(itadIdStr);
        return game.getId() == null ? saveOrFindExisting(game) : game;
    }

    // 게임 저장: 동시에 같은 게임을 저장한 다른 요청이 먼저 저장해서 유니크 제약(itad_id)에 걸리면, 이미 저장된 게임을 다시 조회해서 반환
    // (이 클래스에는 트랜잭션을 걸지 않으므로, 저장 실패 후에도 다시 조회할 수 있음)
    private Game saveOrFindExisting(Game newGame) {
        try {
            return gameRepository.save(newGame);
        } catch (DataIntegrityViolationException e) {
            return gameRepository.findByItadId(newGame.getItadId()).orElseThrow(() -> e);
        }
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
    // 찜하기 전의 게임도 볼 수 있어야 하므로 itadId로 조회: DB에 있으면 저장된 제목/이미지를 쓰고, 없으면 ITAD에서 가져옴 (저장은 하지 않음)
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
                currentPrice,
                discountRate,
                saleEndsAt,
                flag,
                GameDetailResponse.HistoryLow.from(priceResult.getHistoryLow()),
                priceHistory
        );
    }

}
