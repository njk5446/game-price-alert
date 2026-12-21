import axios from "axios";
import { getToken, isSessionCurrent, removeToken } from "../auth/token.ts";

// 백엔드 호출용 공통 인스턴스. vite 프록시(/api)를 거친다
const client = axios.create({
    baseURL: '/api', // 공통 주소 앞부분
})

// 요청마다 토큰 첨부
client.interceptors.request.use((config) => {
    // storage 이벤트 처리 전에 클릭한 경우에도 다른 계정으로 요청하지 않는다.
    if (!isSessionCurrent()) throw new axios.CanceledError('로그인 계정이 변경되었습니다.')
    const token = getToken()
    if (token) {
        config.headers.Authorization = `Bearer ${token}`
    }
    return config
})

// 이전 계정의 늦은 응답으로 현재 화면이나 새 토큰을 변경하지 않는다.
function matchesSession(authorization: unknown) {
    const token = getToken()
    return isSessionCurrent() && authorization === (token ? `Bearer ${token}` : undefined)
}

client.interceptors.response.use(
    (response) => {
        if (!matchesSession(response.config.headers.Authorization)) {
            throw new axios.CanceledError('로그인 계정이 변경되었습니다.')
        }
        return response
    },
    (error) => {
        if (error.config && !matchesSession(error.config.headers?.Authorization)) {
            return Promise.reject(new axios.CanceledError('로그인 계정이 변경되었습니다.'))
        }
        if (error.config && isUnauthorized(error) && getToken()) {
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
