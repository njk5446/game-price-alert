package com.dymun.pricealert.game;


import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name="Game", description = "게임 검색/조회 API")
@RestController
@RequestMapping("/api/games")
@RequiredArgsConstructor
public class GameController {

    private final GameService gameService;

    // 게임 검색 (자동완성): 제목으로 ITAD 검색, game 타입만 반환
    @Operation(summary = "게임 검색", description = "제목으로 게임을 검색 (자동완성)")
    @GetMapping("/search")
    public List<GameSearchResponse> search(@RequestParam String title) {
        return gameService.search(title);
    }

    @Operation(summary = "게임 상세조회", description = "현재가, 역대 최저가, 가격 추이를 조회")
    @GetMapping("/{itadId}/detail")
    public GameDetailResponse getGameDetail(@PathVariable String itadId) {
        return gameService.getGameDetail(itadId);
    }

    @Operation(summary = "할인 중인 게임 목록 조회", description = "현재 할인 중인 게임 목록을 페이지 단위로 조회")
    @GetMapping("/deals")
    public GameListResponse getDeals(
            @RequestParam(defaultValue = "0") int offset,
            @RequestParam(defaultValue = "20") int limit
    ) {
        return gameService.getDeals(offset, limit);
    }


}
