package com.dymun.pricealert.watchlist.service;

import com.dymun.pricealert.watchlist.repository.WatchlistRepository;
import com.dymun.pricealert.watchlist.entity.Watchlist;
import com.dymun.pricealert.watchlist.dto.WatchlistResponse;
import com.dymun.pricealert.game.dto.SteamPrice;
import com.dymun.pricealert.game.entity.Game;
import com.dymun.pricealert.game.repository.GameRepository;
import com.dymun.pricealert.global.exception.ConflictException;
import com.dymun.pricealert.global.exception.NotFoundException;
import com.dymun.pricealert.user.entity.User;
import com.dymun.pricealert.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

// 찜하기의 DB 저장을 담당: 새 게임 저장과 찜 저장을 하나의 트랜잭션으로 묶어서, 찜이 실패하면 새 게임도 함께 취소되게 함
// WatchlistService 안의 메서드로 두면 같은 클래스 안에서 호출하게 되어 @Transactional이 적용되지 않으므로 별도 빈으로 분리
// (외부 API 호출은 WatchlistService가 이 메서드를 부르기 전에 끝내므로, 이 트랜잭션 안에는 외부 호출이 없음)
@Component
@RequiredArgsConstructor
public class AddWatchProcessor {

    private final WatchlistRepository watchlistRepository;
    private final GameRepository gameRepository;
    private final UserRepository userRepository;

    // game: GameService.prepareGame이 준비한 게임. id가 null이면 아직 저장되지 않은 새 게임이므로 여기서 저장
    // steamPrice: 찜할 때 조회한 스팀 현재가와 정가 (조회에 실패했거나 스팀 가격이 없으면 값이 null, 이때는 가격 확인 배치가 나중에 채움)
    @Transactional
    public WatchlistResponse process(Long userId, Game game, Integer targetPrice, SteamPrice steamPrice) {
        Game savedGame = (game.getId() == null) ? gameRepository.save(game) : game;

        if (watchlistRepository.findByUserIdAndGameId(userId, savedGame.getId()).isPresent()) {
            throw new ConflictException("이미 찜한 게임입니다.");
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("사용자를 찾을 수 없습니다"));

        Watchlist watchlist = new Watchlist(user, savedGame, targetPrice);
        if (steamPrice.current() != null) {
            watchlist.updateCurrentPrice(steamPrice.current()); // 현재가와 확인 시각 기록 (알림 판단은 하지 않음, 배치가 함)
            watchlist.updateRegularPrice(steamPrice.regular());
            watchlist.updateDealUrl(steamPrice.url());
        }

        Watchlist saved = watchlistRepository.save(watchlist);
        return WatchlistResponse.from(saved);
    }
}
