package com.dymun.pricealert.watchlist;

import com.dymun.pricealert.game.Game;
import com.dymun.pricealert.game.GameRepository;
import com.dymun.pricealert.global.exception.ForbiddenException;
import com.dymun.pricealert.global.exception.NotFoundException;
import com.dymun.pricealert.user.User;
import com.dymun.pricealert.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

// 찜(Watchlist) 관리를 담당: 찜하기/취소 토글, 내 찜 목록 조회, 목표가 수정
@Service
@RequiredArgsConstructor
public class WatchlistService {

    private final WatchlistRepository watchlistRepository;
    private final GameRepository gameRepository;
    private final UserRepository userRepository;

    // 찜하기/찜취소 토글: 이미 찜한 상태면 취소, 아니면 목표가와 함께 새로 찜
    // 조회 후 삭제/저장이 한 묶음이라 하나의 트랜잭션으로 처리
    @Transactional
    public ToggleWatchResponse toggleWatch(Long userId, Long gameId, Integer targetPrice) {
        Game game = gameRepository.findById(gameId)
                .orElseThrow(() -> new NotFoundException("해당 게임을 찾을 수 없습니다"));

        Optional<Watchlist> existing = watchlistRepository.findByUserIdAndGameId(userId, gameId);

        if (existing.isPresent()) {
            watchlistRepository.delete(existing.get());
            return new ToggleWatchResponse(false, null);
        } else {
            // 새 찜에 연결할 사용자: 조회 쿼리 없이 id로 참조만 가져옴
            User user = userRepository.getReferenceById(userId);
            Watchlist newWatchlist = new Watchlist(user, game, targetPrice);
            Watchlist saved = watchlistRepository.save(newWatchlist);
            return new ToggleWatchResponse(true, saved.getId());
        }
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
    @Transactional
    public void updateTargetPrice(Long userId, Long watchListId, Integer newTargetPrice) {
        Watchlist watchlist = watchlistRepository.findById(watchListId)
                .orElseThrow(() -> new NotFoundException("찜 항목을 찾을 수 없습니다."));

        if (!watchlist.getUser().getId().equals(userId)) {
            throw new ForbiddenException("본인의 찜만 수정할 수 있습니다.");
        }

        watchlist.changeTargetPrice(newTargetPrice);
    }

}
