// 화면에 보여 주는 값 모양을 맞추는 함수 모음

// 서버가 내려주는 할인 배지(flag)를 한글로: N 새 역대 최저가, H 역대 최저가, S 스토어 최저가 (없거나 모르는 값이면 null)
export function flagLabel(flag: string | null | undefined): string | null {
    switch (flag) {
        case 'N': return '새 역대 최저가'
        case 'H': return '역대 최저가'
        case 'S': return '스토어 최저가'
        default: return null
    }
}

// 가격: 천 단위 쉼표와 단위 (서버가 한국 원(KRW)으로 조회함)
export function formatPrice(price: number | null | undefined): string {
    if (price == null) return '확인 전'
    return `${price.toLocaleString('ko-KR')}원`
}

// 할인율 구간: 클수록 눈에 띄는 색을 주기 위한 이름 (색은 CSS의 data-tier에서 정함)
export function discountTier(rate: number): 'low' | 'mid' | 'high' | 'max' {
    if (rate >= 75) return 'max'
    if (rate >= 50) return 'high'
    if (rate >= 30) return 'mid'
    return 'low'
}
