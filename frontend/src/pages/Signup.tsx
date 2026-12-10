import { useState } from 'react'
import type { SyntheticEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { signup } from '../api/auth'
import { getErrorMessage } from '../api/client'

export default function Signup() {
    const [email, setEmail] = useState('')
    const [password, setPassword] = useState('')
    const [error, setError] = useState('')
    const navigate = useNavigate()

    const handleSubmit = async (e: SyntheticEvent) => {
        e.preventDefault()
        setError('')
        try {
            await signup({ email, password })
            navigate('/login') // 가입이 끝나면 로그인 화면으로
        } catch (err) {
            setError(getErrorMessage(err)) // 이미 가입한 이메일(409), 입력 오류(400) 등
        }
    }

    return (
        <form onSubmit={handleSubmit}>
            <h1>회원가입</h1>
            <input
                type="email"
                placeholder="이메일"
                value={email}
                onChange={(e) => setEmail(e.target.value)}
            />
            <input
                type="password"
                placeholder="비밀번호 (8~20자)"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
            />
            <button type="submit">가입하기</button>
            {error && <p style={{ color: 'red' }}>{error}</p>}
            <p>
                이미 계정이 있나요? <Link to="/login">로그인</Link>
            </p>
        </form>
    )
}