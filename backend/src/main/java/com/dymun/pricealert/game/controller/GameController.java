package com.dymun.pricealert.game.controller;


import com.dymun.pricealert.game.service.GameService;
import com.dymun.pricealert.game.entity.Game;
import com.dymun.pricealert.game.dto.GameDetailResponse;
import com.dymun.pricealert.game.dto.GameListResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;


@Tag(name="Game", description = "게임 조회 API")
@RestController
@RequestMapping("/api/games")
@RequiredArgsConstructor
public class GameController {

    private final GameService gameService;

    @Operation(summary = "게임 상세조회", description = "현재가, 역대 최저가, 가격 추이를 조회")
    @GetMapping("/{itadId}/detail")
    public GameDetailResponse getGameDetail(@PathVariable String itadId) {
        return gameService.getGameDetail(itadId);
    }

    @Operation(summary = "할인 중인 게임 목록 조회",
            description = "현재 할인 중인 게임 목록을 페이지 단위로 조회. sort(popular, latest, discount, price), tag(장르, 영어 태그 이름), keyword(제목 검색), onSale(false면 할인 안 하는 게임도 포함)로 정렬과 필터 가능")
    @GetMapping("/deals")
    public GameListResponse getDeals(
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "offset은 0 이상이어야 합니다") int offset,
            @RequestParam(defaultValue = "20")
            @Min(value = 1, message = "limit은 1 이상이어야 합니다")
            @Max(value = 200, message = "limit은 200 이하여야 합니다") int limit,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false)
            @Size(min = 1, max = 50, message = "장르는 1~50자여야 합니다") String tag,
            @RequestParam(required = false)
            @Size(min = 1, max = 100, message = "검색어는 1~100자여야 합니다") String keyword,
            @RequestParam(defaultValue = "true") boolean onSale
    ) {
        return gameService.getDeals(offset, limit, sort, tag, keyword, onSale);
    }


}
