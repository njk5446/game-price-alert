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
    const navigate = useNavigate()
    const { refresh } = useAuth()

    const handleSubmit = async (e: SyntheticEvent) => {
        e.preventDefault() // 새로고침 막기
        setError('')
        try {
            const { accessToken } = await login({ email, password })
            saveToken(accessToken) // 토큰 저장
            await refresh() // 로그인 상태 갱신
            navigate('/watchlist')
        } catch (err) {
            setError(getErrorMessage(err))
        }
    }

    return (
        <form onSubmit={handleSubmit}>
            <h1>로그인</h1>
            <input
                type="email"
                placeholder="이메일"
                value={email}
                onChange={(e) => setEmail(e.target.value)}
            />
            <input
                type="password"
                placeholder="비밀번호"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
            />
            <button type="submit">로그인</button>
            {error && <p style={{ color: 'red' }}>{error}</p>}
            <p>
                계정이 없나요? <Link to="/signup">회원가입</Link>
            </p>
        </form>
    )
}