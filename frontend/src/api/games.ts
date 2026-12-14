import client from './client'

// 검색 결과 한 건 (백엔드 GameSearchResponse)
export interface GameSearchResult {
  itadId: string         // 게임 ID
  title: string          // 제목
  boxart: string | null  // 이미지
}

// 할인 목록 한 건 (백엔드 GameListResponse.GameListItem)
export interface GameListItem {
  itadId: string               // 게임 ID
  title: string                // 제목
  boxart: string | null        // 이미지
  currentPrice: number | null  // 현재가
  regularPrice: number | null  // 정가 (할인 전)
  discountRate: number | null  // 할인율
  flag: string | null          // 할인 배지
}

// 할인 목록 응답 (백엔드 GameListResponse)
export interface GameList {
  games: GameListItem[]  // 현재 페이지 목록
  nextOffset: number     // 다음 페이지 시작 위치
  hasMore: boolean       // 다음 페이지 있는지
}

// 게임 상세 (백엔드 GameDetailResponse)
export interface GameDetail {
  itadId: string                 // 게임 ID
  title: string                  // 제목
  boxart: string | null          // 이미지
  currentPrice: number | null    // 현재가
  discountRate: number | null    // 할인율
  saleEndsAt: string | null      // 할인 종료 시점
  flag: string | null            // 할인 배지
  historyLow: HistoryLow | null  // 역대 최저가
  priceHistory: PriceHistoryItem[]  // 가격 변동 이력
}

// 역대 최저가
export interface HistoryLow {
  all: number | null     // 전체 기간
  year1: number | null   // 1년
  month3: number | null  // 3개월
}

// 가격 변동 이력
export interface PriceHistoryItem {
  changedAt: string          // 변동 시점
  price: number | null       // 판매가
  regularPrice: number | null  // 정가
  discountRate: number | null  // 할인율
}

export const getGameDetail = async (itadId: string): Promise<GameDetail> => {
  const res = await client.get<GameDetail>(`/games/${itadId}/detail`)
  return res.data
}

export const searchGames = async (title: string): Promise<GameSearchResult[]> => {
  const res = await client.get<GameSearchResult[]>('/games/search', { params: { title } })
  return res.data
}

// 할인 목록 조회: tag(장르)와 sort(discount, price)는 없으면 서버가 전체, 기본 정렬로 처리
export const getDeals = async (
  offset = 0,
  limit = 20,
  tag?: string | null,
  sort?: string,
): Promise<GameList> => {
  const res = await client.get<GameList>('/games/deals', {
    params: { offset, limit, tag: tag || undefined, sort: sort || undefined }, // 빈 값은 요청에 싣지 않음
  })
  return res.data
}