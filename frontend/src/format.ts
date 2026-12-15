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

// 날짜: 2026-12-07T18:23:20Z → 26.12.07 (보는 사람의 시간대 기준). 연도는 두 자리로 줄여 좁은 화면에서도 한 줄에 들어가게 함
export function formatDate(iso: string | null | undefined): string {
    const full = formatFullDate(iso)
    return full === '-' ? full : full.slice(2)
}

// 연도를 네 자리로 보여 주는 날짜 (2026.12.07): 할인 종료일처럼 연도를 분명히 알려야 하는 곳에서 씀
export function formatFullDate(iso: string | null | undefined): string {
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

// 할인 기간 표시: 시작일 ~ 끝난 날 (끝이 없으면 진행 중). 끝난 날이 시작과 같은 해면 연도를 생략함
export function formatRange(startIso: string, endIso: string | null): string {
    const start = formatDate(startIso)
    if (!endIso) return `${start} ~ 진행 중`
    const end = formatDate(endIso)
    return `${start} ~ ${end.slice(0, 2) === start.slice(0, 2) ? end.slice(3) : end}`
}

// 할인이 며칠 이어졌는지: 끝나지 않았으면 지금까지 (최소 1일)
export function durationDays(startIso: string, endIso: string | null, now: number): number {
    const end = endIso ? new Date(endIso).getTime() : now
    return Math.max(1, Math.round((end - new Date(startIso).getTime()) / 86_400_000))
}
