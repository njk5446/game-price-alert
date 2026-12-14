import { useEffect } from 'react'
import { Link, Navigate, useLocation } from 'react-router-dom'
import { useAuth } from '../auth/AuthContext'

// 회원 탈퇴를 마친 뒤 보여 주는 화면
// 탈퇴 직후에만 보이게 하려고 이동할 때 넘긴 표시(state)를 확인하고, 주소를 직접 입력해 들어오면 홈으로 보냄
// 로그아웃은 여기서 처리: 내 계정 화면에서 먼저 로그아웃하면 "로그인 필요" 보호가 먼저 반응해 로그인 화면으로 튕김
export default function AccountDeleted() {
    const location = useLocation()
    const { logout } = useAuth()
    const deleted = (location.state as { deleted?: boolean } | null)?.deleted === true

    useEffect(() => {
        if (deleted) logout()
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [deleted])

    if (!deleted) return <Navigate to="/" replace />

    return (
        <div className="auth-form auth-complete">
            <h1>탈퇴가 완료되었어요</h1>
            <p>
                그동안 GG Alert를 이용해 주셔서 감사합니다.
                <br />
                필요할 때 언제든 다시 가입하실 수 있어요.
            </p>
            <Link to="/" className="auth-submit auth-link-button">홈으로 가기</Link>
        </div>
    )
}
