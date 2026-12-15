import { useState, type SyntheticEvent } from "react";
import { Link, useNavigate } from 'react-router-dom'
import { login } from "../api/auth";
import { getErrorMessage } from "../api/client";
import {useAuth} from "../auth/AuthContext.tsx";
import {saveToken} from "../auth/token.ts";

export default function Login() {
    const [email, setEmail] = useState('')
    const [password, setPassword] = useState('')
    const [error, setError] = useState('')
    const [submitting, setSubmitting] = useState(false) // 중복 클릭 방지
    const navigate = useNavigate()
    const { refresh } = useAuth()

    const handleSubmit = async (e: SyntheticEvent) => {
        e.preventDefault() // 새로고침 막기
        setError('')
        setSubmitting(true)
        try {
            const { accessToken } = await login({ email, password })
            saveToken(accessToken) // 토큰 저장
            await refresh() // 로그인 상태 갱신
            navigate('/')
        } catch (err) {
            setError(getErrorMessage(err))
        } finally {
            setSubmitting(false)
        }
    }

    return (
        <form className="auth-form" onSubmit={handleSubmit}>
            <h1>로그인</h1>

            <div className="auth-field">
                <div className="auth-label-row">
                    <label htmlFor="login-email">이메일</label>
                </div>
                <input
                    id="login-email"
                    className="auth-input"
                    type="email"
                    autoComplete="email"
                    placeholder="example@email.com"
                    value={email}
                    onChange={(e) => setEmail(e.target.value.trim())}
                />
            </div>

            <div className="auth-field">
                <div className="auth-label-row">
                    <label htmlFor="login-password">비밀번호</label>
                </div>
                <input
                    id="login-password"
                    className="auth-input"
                    type="password"
                    autoComplete="current-password"
                    placeholder="비밀번호 입력"
                    value={password}
                    onChange={(e) => setPassword(e.target.value)}
                />
                <Link to="/forgot-password" className="auth-forgot">비밀번호를 잊으셨나요?</Link>
            </div>

            <button type="submit" className="auth-submit" disabled={!email || !password || submitting}>
                로그인
            </button>
            {error && <p className="auth-hint error auth-error">{error}</p>}
            <div className="auth-alt">
                <span>처음이세요?</span>
                <Link to="/signup" className="auth-alt-link">회원가입</Link>
            </div>
        </form>
    )
}
