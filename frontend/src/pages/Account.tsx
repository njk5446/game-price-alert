import { useState } from 'react'
import type { SyntheticEvent } from 'react'
import { useNavigate } from 'react-router-dom'
import { deleteAccount } from '../api/auth'
import { getErrorMessage } from '../api/client'
import { useAuth } from '../auth/AuthContext'
import { removeToken } from '../auth/token'
import Modal from '../components/Modal'

// 내 계정: 가입 정보를 보여 주고, 맨 아래에 회원 탈퇴를 둠
export default function Account() {
    const { me } = useAuth()
    const navigate = useNavigate()
    const [confirming, setConfirming] = useState(false)
    const [password, setPassword] = useState('')
    const [error, setError] = useState('')
    const [submitting, setSubmitting] = useState(false) // 중복 클릭 방지

    if (!me) return null // RequireAuth가 먼저 막지만 타입상 필요

    const close = () => {
        if (submitting) return
        setConfirming(false)
        setPassword('')
        setError('')
    }

    const handleDelete = async (e: SyntheticEvent) => {
        e.preventDefault()
        if (!password || submitting) return
        setError('')
        setSubmitting(true)
        try {
            await deleteAccount(password)
            // 완료 화면을 다시 열 때 다른 계정이 로그아웃되지 않도록 탈퇴 성공 시점에만 토큰을 지운다.
            removeToken()
            navigate('/account/deleted', { replace: true, state: { deleted: true } })
        } catch (err) {
            // 비밀번호가 틀리면 서버가 400과 이유를 줌: 창 안에 그대로 보여 줌
            setError(getErrorMessage(err))
            setSubmitting(false)
        }
    }

    return (
        <main className="page account-page">
            <h1>내 계정</h1>

            <section className="account-card">
                <h2>가입 정보</h2>
                <dl>
                    <div className="account-row">
                        <dt>이메일</dt>
                        <dd>{me.email}</dd>
                    </div>
                </dl>
            </section>

            <section className="account-card account-danger">
                <h2>회원 탈퇴</h2>
                <p>탈퇴하면 계정과 찜 목록, 알림 기록이 모두 삭제되고 되돌릴 수 없어요.</p>
                <button type="button" className="btn-danger-solid" onClick={() => setConfirming(true)}>
                    회원 탈퇴
                </button>
            </section>

            {confirming && (
                <Modal title="정말 탈퇴할까요?" onClose={close}>
                    <form onSubmit={handleDelete} noValidate>
                        <p className="modal-desc">계정과 찜 목록, 알림 기록이 모두 삭제되고 되돌릴 수 없어요. 계속하려면 비밀번호를 입력해 주세요.</p>
                        <div className="auth-label-row">
                            <label htmlFor="delete-password">비밀번호</label>
                        </div>
                        <input
                            id="delete-password"
                            className="auth-input"
                            type="password"
                            autoComplete="current-password"
                            autoFocus
                            value={password}
                            onChange={(e) => { setPassword(e.target.value); setError('') }}
                        />
                        <p className={`modal-message ${error ? 'error' : 'muted'}`} role="status">{error}</p>
                        <div className="modal-actions">
                            <button type="button" className="btn-secondary" onClick={close} disabled={submitting}>취소</button>
                            <button type="submit" className="btn-danger-solid" disabled={!password || submitting}>
                                {submitting ? '탈퇴 중' : '탈퇴하기'}
                            </button>
                        </div>
                    </form>
                </Modal>
            )}
        </main>
    )
}
