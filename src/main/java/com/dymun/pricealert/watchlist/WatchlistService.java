package com.dymun.pricealert.watchlist;

import com.dymun.pricealert.game.Game;
import com.dymun.pricealert.game.GameRepository;
import com.dymun.pricealert.global.exception.ConflictException;
import com.dymun.pricealert.global.exception.ForbiddenException;
import com.dymun.pricealert.global.exception.NotFoundException;
import com.dymun.pricealert.user.User;
import com.dymun.pricealert.user.UserRepository;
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
    private final GameRepository gameRepository;
    private final UserRepository userRepository;

    // 찜하기: 목표가와 함께 새로 찜, 이미 찜한 게임이면 409
    // 조회 후 저장이 한 묶음이라 하나의 트랜잭션으로 처리
    @Transactional
    public WatchlistResponse addWatch(Long userId, Long gameId, Integer targetPrice) {
        Game game = gameRepository.findById(gameId)
                .orElseThrow(() -> new NotFoundException("해당 게임을 찾을 수 없습니다"));

        if (watchlistRepository.findByUserIdAndGameId(userId, gameId).isPresent()) {
            throw new ConflictException("이미 찜한 게임입니다.");
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("사용자를 찾을 수 없습니다"));
        Watchlist newWatchlist = new Watchlist(user, game, targetPrice);

        // 같은 사용자의 동시 요청이 위 확인 이후에 먼저 저장했다면 유니크 제약(user_id, game_id)에 걸림 -> 409
        try {
            return WatchlistResponse.from(watchlistRepository.save(newWatchlist));
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("이미 찜한 게임입니다.");
        }
    }

    // 찜 삭제: 본인의 찜만 삭제 가능
    @Transactional
    public void removeWatch(Long userId, Long watchlistId) {
        Watchlist watchlist = findOwnedWatchlist(userId, watchlistId);
        watchlistRepository.delete(watchlist);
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
    public void updateTargetPrice(Long userId, Long watchlistId, Integer newTargetPrice) {
        Watchlist watchlist = findOwnedWatchlist(userId, watchlistId);
        watchlist.changeTargetPrice(newTargetPrice);
    }

    // 찜 한 건 조회 + 본인 것인지 확인 (없으면 404, 남의 것이면 403)
    private Watchlist findOwnedWatchlist(Long userId, Long watchlistId) {
        Watchlist watchlist = watchlistRepository.findById(watchlistId)
                .orElseThrow(() -> new NotFoundException("찜 항목을 찾을 수 없습니다."));

        if (!watchlist.getUser().getId().equals(userId)) {
            throw new ForbiddenException("본인의 찜만 접근할 수 있습니다.");
        }
        return watchlist;
    }

}
