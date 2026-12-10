import type { ReactNode } from 'react'
import { Navigate } from 'react-router-dom'
import { useAuth } from '../auth/AuthContext'

// 로그인 필요 화면 보호
export default function RequireAuth({ children }: { children: ReactNode }) {
    const { me, loading } = useAuth()

    if (loading) return null // 확인 중에는 아무것도 안 그림
    if (!me) return <Navigate to="/login" replace /> // 비로그인 → 로그인 화면

    return <>{children}</>
}