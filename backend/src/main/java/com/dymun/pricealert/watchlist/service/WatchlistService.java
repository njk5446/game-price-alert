package com.dymun.pricealert.watchlist.service;

import com.dymun.pricealert.watchlist.repository.WatchlistRepository;
import com.dymun.pricealert.watchlist.entity.Watchlist;
import com.dymun.pricealert.watchlist.dto.WatchlistResponse;
import com.dymun.pricealert.game.dto.SteamPrice;
import com.dymun.pricealert.game.entity.Game;
import com.dymun.pricealert.game.service.GameService;
import com.dymun.pricealert.global.exception.ConflictException;
import com.dymun.pricealert.global.exception.ForbiddenException;
import com.dymun.pricealert.global.exception.NotFoundException;
import com.dymun.pricealert.notification.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

// 찜(Watchlist) 관리를 담당: 찜하기, 찜 삭제, 내 찜 목록 조회, 목표가 수정
@Service
@RequiredArgsConstructor
public class WatchlistService {

    private final WatchlistRepository watchlistRepository;
    private final GameService gameService;
    private final AddWatchProcessor addWatchProcessor;
    private final NotificationService notificationService;

    // 찜하기: 목표가와 함께 새로 찜, 이미 찜한 게임이면 409
    // 이 메서드는 트랜잭션 없이 순서만 조율한다: ① 게임 준비(필요하면 ITAD 호출) → ② 현재가와 정가 조회(ITAD 호출) → ③ 저장(AddWatchProcessor, 트랜잭션)
    // 외부 API 호출을 트랜잭션 밖에 두면서, 새 게임 저장과 찜 저장은 하나로 묶기 위한 구조
    // 현재가와 정가를 찜과 함께 저장해서, 찜 목록에 다음 가격 확인 배치를 기다리지 않고 바로 가격이 보이게 함
    public WatchlistResponse addWatch(Long userId, String itadId, Integer targetPrice) {
        Game game = gameService.prepareGame(itadId);
        SteamPrice steamPrice = gameService.findSteamPrice(game.getItadId().toString());

        try {
            return addWatchProcessor.process(userId, game, targetPrice, steamPrice);
        } catch (DataIntegrityViolationException e) {
            // 동시 요청이 먼저 게임이나 찜을 저장해서 유니크 제약에 걸림 (트랜잭션 안에서는 복구할 수 없으므로 바깥에서 한 번 더 시도)
            // 두 번째 시도에서는 게임이 이미 저장돼 있어서, 찜이 중복이면 409, 아니면 정상 저장됨 (조회해 둔 가격을 그대로 사용)
            return retryAddWatch(userId, itadId, targetPrice, steamPrice);
        }
    }

    private WatchlistResponse retryAddWatch(Long userId, String itadId, Integer targetPrice, SteamPrice steamPrice) {
        try {
            return addWatchProcessor.process(userId, gameService.prepareGame(itadId), targetPrice, steamPrice);
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("동시에 처리된 요청입니다. 잠시 후 다시 시도해 주세요.");
        }
    }

    // 찜 삭제: 본인의 찜만 삭제 가능, 이 게임의 보내지 않은 알림(PENDING)도 함께 취소
    @Transactional
    public void removeWatch(Long userId, Long watchlistId) {
        Watchlist watchlist = findOwnedWatchlist(userId, watchlistId);
        Long gameId = watchlist.getGame().getId();
        watchlistRepository.delete(watchlist);
        notificationService.cancelPending(userId, gameId);
    }

    // 내 찜 목록 조회 (읽기 전용)
    @Transactional(readOnly = true)
    public List<WatchlistResponse> getMyWatchList(Long userId) {
        List<WatchlistResponse> responses = new ArrayList<>();
        for (Watchlist watchlist : watchlistRepository.findByUserIdWithGame(userId)) {
            responses.add(WatchlistResponse.from(watchlist));
        }
        return responses;
    }


    // 목표가 수정 (게임 상세화면): 본인의 찜만 수정 가능
    // 마지막으로 수정한 목표가 기준으로만 알림을 받도록, 보내지 않은 이전 알림(PENDING)은 취소하고 다음 가격 확인 때 새로 판단
    // 값이 그대로면 아무것도 하지 않음: 같은 값으로 저장했는데 정상 알림이 취소되거나 중복 발송되는 것을 막기 위해
    @Transactional
    public void updateTargetPrice(Long userId, Long watchlistId, Integer newTargetPrice) {
        Watchlist watchlist = findOwnedWatchlist(userId, watchlistId);
        if (watchlist.getTargetPrice().equals(newTargetPrice)) {
            return;
        }
        watchlist.changeTargetPrice(newTargetPrice);
        notificationService.cancelPending(userId, watchlist.getGame().getId());
    }

    // 찜 한 건 조회 + 본인 것인지 확인 (없으면 404, 남의 것이면 403)
    private Watchlist findOwnedWatchlist(Long userId, Long watchlistId) {
        Watchlist watchlist = watchlistRepository.findForUpdateById(watchlistId)
                .orElseThrow(() -> new NotFoundException("찜 항목을 찾을 수 없습니다."));

        if (!watchlist.getUser().getId().equals(userId)) {
            throw new ForbiddenException("본인의 찜만 접근할 수 있습니다.");
        }
        return watchlist;
    }

}
