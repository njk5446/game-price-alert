import { useEffect } from 'react'
import { Link, Navigate, useLocation } from 'react-router-dom'
import { useAuth } from '../auth/AuthContext'
import { getToken } from '../auth/token'

// 회원 탈퇴를 마친 뒤 보여 주는 화면
// 탈퇴 직후에만 보이게 하려고 이동할 때 넘긴 표시(state)를 확인하고, 주소를 직접 입력해 들어오면 홈으로 보냄
// 탈퇴한 탭의 화면 상태만 갱신한다. 새 계정이 로그인했다면 홈으로 보낸다.
export default function AccountDeleted() {
    const location = useLocation()
    const { refresh } = useAuth()
    const deleted = !getToken() && (location.state as { deleted?: boolean } | null)?.deleted === true

    useEffect(() => {
        if (deleted) void refresh()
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
