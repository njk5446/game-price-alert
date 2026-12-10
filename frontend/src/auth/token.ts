const TOKEN_KEY = 'accessToken'

// 토큰 조회
export const getToken = () => localStorage.getItem(TOKEN_KEY)

// 토큰 저장
export const saveToken = (token: string) => localStorage.setItem(TOKEN_KEY, token)

// 토큰 삭제
export const removeToken = () => localStorage.removeItem(TOKEN_KEY)