const TOKEN_KEY = 'accessToken'

// 다른 탭에서 로그인해도 현재 화면이 새 계정의 토큰을 바로 쓰지 않도록 분리한다.
let tabToken = localStorage.getItem(TOKEN_KEY)
export const getToken = () => tabToken
export const isSessionCurrent = () => tabToken === localStorage.getItem(TOKEN_KEY)

// 토큰 저장
export function saveToken(token: string) {
    localStorage.setItem(TOKEN_KEY, token)
    tabToken = token
}

// 토큰 삭제
export function removeToken() {
    if (isSessionCurrent()) localStorage.removeItem(TOKEN_KEY)
    tabToken = null
}

export function watchSessionChanges() {
    const sync = () => {
        // 찜 목록, 열린 모달 등 이전 계정의 화면 상태도 함께 초기화한다.
        if (!isSessionCurrent()) window.location.reload()
    }
    window.addEventListener('storage', sync)
    window.addEventListener('pageshow', sync)
    sync()
    return () => {
        window.removeEventListener('storage', sync)
        window.removeEventListener('pageshow', sync)
    }
}
