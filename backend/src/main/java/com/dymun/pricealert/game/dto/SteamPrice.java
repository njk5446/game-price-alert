package com.dymun.pricealert.game.dto;

// 스팀의 현재가, 정가, 구매 링크 (스팀에서 팔지 않거나 조회에 실패했으면 두 값 모두 null)
public record SteamPrice(Integer current, Integer regular, String url) {

    public static final SteamPrice NONE = new SteamPrice(null, null, null);
}
