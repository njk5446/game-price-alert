import { createContext, useContext, useEffect, useState } from 'react'
import type { ReactNode } from 'react'
import { getMe } from '../api/auth'
import type { Me } from '../api/auth'
import { isUnauthorized } from '../api/client'
import { getToken, removeToken, watchSessionChanges } from './token'

// 공유할 값
interface AuthContextValue {
    me: Me | null // null이면 로그아웃 상태
    loading: boolean // 최초 확인 중
    refresh: () => Promise<void>
    logout: () => void
}

const AuthContext = createContext<AuthContextValue | null>(null)

export function AuthProvider({ children }: { children: ReactNode }) {
    const [me, setMe] = useState<Me | null>(null)
    const [loading, setLoading] = useState(true)

    useEffect(watchSessionChanges, [])

    // 내 정보 다시 조회
    const refresh = async () => {
        if (!getToken()) {
            setMe(null) // 토큰이 없으면 서버에 묻지 않고 로그아웃 상태
            return
        }
        try {
            setMe(await getMe())
        } catch (err) {
            if (isUnauthorized(err)) {
                setMe(null) // 401 → 로그아웃 상태
            }
            // 그 외(네트워크 오류, 502 등)는 기존 상태 유지
        }
    }

    // 로그아웃: 토큰만 지우면 끝
    const logout = () => {
        removeToken()
        setMe(null)
    }

    // 만료 신호를 받으면 안내 후 로그아웃 상태로
    useEffect(() => {
        const onExpired = () => {
            alert('로그인이 만료되어 로그아웃되었습니다. 다시 로그인해 주세요.')
            setMe(null)
        }
        window.addEventListener('auth-expired', onExpired)
        return () => window.removeEventListener('auth-expired', onExpired)
    }, [])

    // 앱 시작 시 한 번 조회
    useEffect(() => {
        const init = async () => {
            await refresh()
            setLoading(false)
        }
        init()
    }, [])

    return (
        <AuthContext.Provider value={{ me, loading, refresh, logout }}>
            {children}
        </AuthContext.Provider>
    )
}

// 꺼내 쓰는 훅
export function useAuth() {
    const value = useContext(AuthContext)
    if (!value) throw new Error('AuthProvider 안에서만 사용할 수 있습니다.')
    return value
}
