import type { Watchlist } from './api/watchlist'

// 알림 처리 시점과 관계없이 화면에 표시된 가격으로 도달 여부를 판단한다.
export function hasReachedTarget(item: Pick<Watchlist, 'currentPrice' | 'targetPrice'>) {
    return item.currentPrice != null && item.currentPrice <= item.targetPrice
}
