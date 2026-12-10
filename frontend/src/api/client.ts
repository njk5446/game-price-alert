import axios from "axios";
import { getToken, removeToken } from "../auth/token.ts";

// 백엔드 호출용 공통 인스턴스. vite 프록시(/api)를 거친다
const client = axios.create({
    baseURL: '/api', // 공통 주소 앞부분
})

// 요청마다 토큰 첨부
client.interceptors.request.use((config) => {
    const token = getToken()
    if (token) {
        config.headers.Authorization = `Bearer ${token}`
    }
    return config
})

// 응답마다 401 확인 (토큰이 있었는데 401이면 만료/변조)
client.interceptors.response.use(
    (response) => response,
    (error) => {
        if (isUnauthorized(error) && getToken()) {
            removeToken()
            window.dispatchEvent(new Event('auth-expired')) // 만료 신호
        }
        return Promise.reject(error)
    }
)

// 백엔드의 오류 응답은 모두 {"message": ...} 형식
interface ErrorResponse {
    message: string
}

// 오류에서 사용자에게 보여줄 메시지를 꺼낸다
export function getErrorMessage(error: unknown): string {
    if (axios.isAxiosError<ErrorResponse>(error)) {
        return error.response?.data?.message ?? '요청에 실패했습니다.'
    }
    return '알 수 없는 오류가 발생했습니다.'
}

// 로그인이 필요한 오류(401)인지
export function isUnauthorized(error: unknown): boolean {
    return axios.isAxiosError(error) && error.response?.status === 401
}

export default client