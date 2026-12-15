package com.dymun.pricealert.watchlist.controller;

import com.dymun.pricealert.watchlist.service.WatchlistService;
import com.dymun.pricealert.watchlist.entity.Watchlist;
import com.dymun.pricealert.watchlist.dto.AddWatchRequest;
import com.dymun.pricealert.watchlist.dto.UpdateTargetPriceRequest;
import com.dymun.pricealert.watchlist.dto.WatchlistResponse;
import com.dymun.pricealert.user.security.CustomUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name="Watchlist", description = "찜하기/찜 목록 관리 API")
@RestController
@RequestMapping("/api/watchlist")
@RequiredArgsConstructor
public class WatchlistController {

    private final WatchlistService watchlistService;

    @Operation(summary = "내 찜 목록 조회", description = "로그인한 사용자가 찜한 게임 목록을 조회")
    @GetMapping
    public List<WatchlistResponse> getMyWatchList(@AuthenticationPrincipal CustomUserDetails userDetails) {
        return watchlistService.getMyWatchList(userDetails.getUserId());
    }

    @Operation(summary = "찜하기", description = "게임을 목표가와 함께 찜 (이미 찜한 게임이면 409)")
    @PostMapping
    public WatchlistResponse addWatch(@AuthenticationPrincipal CustomUserDetails userDetails,
                                      @Valid @RequestBody AddWatchRequest req) {
        return watchlistService.addWatch(userDetails.getUserId(), req.getItadId(), req.getTargetPrice());
    }

    @Operation(summary = "찜 삭제", description = "찜한 게임을 삭제 (본인의 찜만 가능)")
    @DeleteMapping("/{watchlistId}")
    public void removeWatch(@AuthenticationPrincipal CustomUserDetails userDetails,
                            @PathVariable Long watchlistId) {
        watchlistService.removeWatch(userDetails.getUserId(), watchlistId);
    }

    @Operation(summary = "목표가 수정", description = "찜한 게임의 목표가를 수정")
    @PutMapping("/{watchlistId}")
    public void updateTargetPrice(@AuthenticationPrincipal CustomUserDetails userDetails,
                                  @PathVariable Long watchlistId,
                                  @Valid @RequestBody UpdateTargetPriceRequest req) {
        watchlistService.updateTargetPrice(userDetails.getUserId(), watchlistId, req.getNewTargetPrice());
    }
}
