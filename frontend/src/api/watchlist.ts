import client from "./client"

// 찜 목록 한 건
export interface Watchlist {
  watchlistId: number           // 찜 ID
  itadId: string                // 게임 ID
  title: string                 // 제목
  boxart: string | null         // 이미지
  targetPrice: number           // 목표가
  currentPrice: number | null   // 현재가 (확인 전이면 null)
  regularPrice: number | null   // 정가 (목표가 슬라이더의 기준, 확인 전이면 null)
  dealUrl: string | null         // 스토어 구매 링크 (확인 전이면 null)
  lastCheckedAt: string | null  // 마지막 확인 시각
  isBelowTarget: boolean        // 목표가 이하 여부
}

// 찜하기 목록 조회
export const getMyWatchlist = async (): Promise<Watchlist[]> => {
  const res = await client.get<Watchlist[]>('/watchlist')
  return res.data
}

// 찜하기
export const addWatch = async (itadId: string, targetPrice: number): Promise<Watchlist> => {
  const res = await client.post<Watchlist>('/watchlist', { itadId, targetPrice })
  return res.data
}

// 찜 목표가 수정
export const updateTargetPrice = (watchlistId: number, newTargetPrice: number) =>
    client.put(`/watchlist/${watchlistId}`, { newTargetPrice })

// 찜 삭제
export const removeWatch = (watchlistId: number) =>
    client.delete(`/watchlist/${watchlistId}`)