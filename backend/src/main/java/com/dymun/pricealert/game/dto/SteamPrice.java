package com.dymun.pricealert.game.dto;

// 스팀의 현재가와 정가 (스팀에서 팔지 않거나 조회에 실패했으면 두 값 모두 null)
public record SteamPrice(Integer current, Integer regular) {

    public static final SteamPrice NONE = new SteamPrice(null, null);
}
