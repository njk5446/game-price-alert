package com.dymun.pricealert.watchlist;

import com.dymun.pricealert.game.Game;
import com.dymun.pricealert.user.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface WatchlistRepository extends JpaRepository<Watchlist, Long> {

    // 내 찜 목록 화면 (로그인한 한 사람의 찜만)
    @Query("SELECT w FROM Watchlist w JOIN FETCH w.game WHERE w.user = :user")
    List<Watchlist> findByUserWithGame(@Param("user") User user);

    // 이 사용자가 이 게임을 이미 찜했는지 확인 (있으면 그 찜, 없으면 빈 값) - 찜하기/취소 토글에서 사용
    Optional<Watchlist> findByUserAndGame(User user, Game game);

    // 모든 사용자의 찜 전체
    @Query("SELECT w FROM Watchlist w JOIN FETCH w.game JOIN FETCH w.user")
    List<Watchlist> findAllWithGameAndUser();
}
