package com.dymun.pricealert.game.repository;

import com.dymun.pricealert.game.entity.Game;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface GameRepository extends JpaRepository<Game, Long> {

    // 찜하려는 게임이 이미 저장돼 있는지 확인 (있으면 그 게임을 재사용, 없으면 ITAD에서 확인해서 저장)
    Optional<Game> findByItadId(UUID itadID);
}
