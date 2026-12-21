package com.dymun.pricealert.watchlist.repository;

import com.dymun.pricealert.watchlist.entity.Watchlist;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface WatchlistRepository extends JpaRepository<Watchlist, Long> {

    // 가격 확인, 목표가 수정, 삭제가 같은 찜을 변경할 때만 순서대로 처리한다.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Watchlist> findForUpdateById(Long id);

    // 내 찜 목록 화면 (로그인한 한 사람의 찜만)
    @Query("SELECT w FROM Watchlist w JOIN FETCH w.game WHERE w.user.id = :userId")
    List<Watchlist> findByUserIdWithGame(@Param("userId") Long userId);

    // 이 사용자가 이 게임을 이미 찜했는지 확인 (있으면 그 찜, 없으면 빈 값) - 찜하기에서 중복 확인에 사용
    Optional<Watchlist> findByUserIdAndGameId(Long userId, Long gameId);

    // 회원 탈퇴: 이 사용자의 찜을 한 번에 삭제 (벌크 삭제라 영속성 컨텍스트를 비워서 삭제 전 상태가 남지 않게 함)
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM Watchlist w WHERE w.user.id = :userId")
    void deleteByUserId(@Param("userId") Long userId);

    // 모든 사용자의 찜 전체 (가격 확인 배치에서 사용)
    @Query("SELECT w FROM Watchlist w JOIN FETCH w.game JOIN FETCH w.user")
    List<Watchlist> findAllWithGameAndUser();
}
