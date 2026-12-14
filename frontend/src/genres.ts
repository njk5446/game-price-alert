// 홈 화면의 장르 칩 목록: label은 화면에 보이는 한국어, tag는 서버(ITAD)에 보내는 영어 태그 이름
// tag가 null이면 전체 (필터 없음)
// 주의: 태그 철자는 ITAD 기준이라, 결과가 비어 있으면 실제 태그 이름과 같은지 확인해야 함
export interface Genre {
    label: string
    tag: string | null
}

export const GENRES: Genre[] = [
    { label: '전체', tag: null },
    { label: '액션', tag: 'Action' },
    { label: '어드벤처', tag: 'Adventure' },
    { label: 'RPG', tag: 'RPG' },
    { label: '전략', tag: 'Strategy' },
    { label: '시뮬레이션', tag: 'Simulation' },
    { label: '인디', tag: 'Indie' },
    { label: '캐주얼', tag: 'Casual' },
    { label: '퍼즐', tag: 'Puzzle' },
    { label: '공포', tag: 'Horror' },
    { label: '슈팅', tag: 'Shooter' },
    { label: '플랫포머', tag: 'Platformer' },
    { label: '로그라이크', tag: 'Roguelike' },
    { label: '스포츠', tag: 'Sports' },
    { label: '레이싱', tag: 'Racing' },
]

// 정렬 선택지: value는 서버가 받는 값
export const SORTS = [
    { label: '인기 순', value: 'popular' },
    { label: '최신 순', value: 'latest' },
    { label: '할인율 높은 순', value: 'discount' },
    { label: '낮은 가격 순', value: 'price' },
]

// 정렬을 고르지 않았을 때의 기본값: 인기 순 (주소에 sort가 없으면 이 값으로 봄)
export const DEFAULT_SORT = 'popular'
