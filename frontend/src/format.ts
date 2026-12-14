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

// 날짜: 2026-12-07T18:23:20Z → 2026.12.07 (보는 사람의 시간대 기준)
export function formatDate(iso: string | null | undefined): string {
    if (!iso) return '-'
    const d = new Date(iso)
    if (Number.isNaN(d.getTime())) return '-'
    const mm = String(d.getMonth() + 1).padStart(2, '0')
    const dd = String(d.getDate()).padStart(2, '0')
    return `${d.getFullYear()}.${mm}.${dd}`
}

// 할인 종료까지 남은 시간 안내: 3일 이하면 급한 상태(urgent)로 알림
// 날짜 단위로 올림해서 계산 (남은 시간이 하루 미만이면 "오늘 종료")
export function saleEndInfo(iso: string, now: number): { label: string; urgent: boolean; expired: boolean } {
    const end = new Date(iso).getTime()
    if (Number.isNaN(end)) return { label: '', urgent: false, expired: false }
    const msLeft = end - now
    if (msLeft <= 0) return { label: '할인이 종료됐어요', urgent: false, expired: true }
    const daysLeft = Math.ceil(msLeft / 86_400_000)
    const hoursLeft = Math.ceil(msLeft / 3_600_000)
    if (msLeft < 86_400_000) return { label: hoursLeft <= 1 ? '1시간 안에 종료' : `${hoursLeft}시간 뒤 종료`, urgent: true, expired: false }
    return { label: `${daysLeft}일 뒤 종료`, urgent: daysLeft <= 3, expired: false }
}
