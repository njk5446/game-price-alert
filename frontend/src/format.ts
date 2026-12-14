// 화면에 보여 주는 값 모양을 맞추는 함수 모음

// 가격: 천 단위 쉼표와 단위 (서버가 한국 원(KRW)으로 조회함)
export function formatPrice(price: number | null | undefined): string {
    if (price == null) return '확인 전'
    return `${price.toLocaleString('ko-KR')}원`
}
