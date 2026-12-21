import { useEffect, useState } from 'react'
import type { SyntheticEvent } from 'react'
import { Link } from 'react-router-dom'
import { isAxiosError } from 'axios'
import { sendEmailCode, signup, verifyEmailCode } from '../api/auth'
import { getErrorMessage } from '../api/client'
import type { Hint } from '../auth/hint'
import {
    isPasswordValid,
    validateEmail,
    validatePasswordConfirm,
} from '../auth/validation'
import EmailCodeModal from '../components/EmailCodeModal'

// 이메일 인증 진행 단계
// sendFailed: 발송이 거부됨 (이미 가입된 이메일, 너무 잦은 요청, 잠김, 메일 서버 오류 등) - 서버가 준 안내 문구를 보여 줌
type Verification =
    | { email: string; stage: 'sending' | 'sent' | 'verifying' }
    | { email: string; stage: 'sendFailed'; message: string }
    | { email: string; stage: 'verified'; signupToken: string }

const PASSWORD_HINT = '8~64자, 영문·숫자·특수문자를 모두 포함 (한글·공백 불가)'

// 서버의 재발송 간격(30초)과 맞춤: 이 시간 동안 "다시 받기"를 막아 불필요한 429 오류를 피함 (최종 제한은 서버가 함)
const RESEND_SECONDS = 30

export default function Signup() {
    const [email, setEmail] = useState('')
    const [password, setPassword] = useState('')
    const [passwordConfirm, setPasswordConfirm] = useState('')
    // 입력칸을 한 번 떠난 뒤부터 오류를 보여 주기 위한 표시 (처음부터 빨간 오류가 가득하지 않게)
    const [touched, setTouched] = useState({ email: false, password: false, passwordConfirm: false })
    // 어떤 이메일의 인증 상태인지 함께 보관: 인증 전에 이메일을 고치면 상태가 자동으로 무효가 됨
    const [verification, setVerification] = useState<Verification | null>(null)
    const [modalOpen, setModalOpen] = useState(false) // 인증번호 입력 창이 열려 있는지
    const [code, setCode] = useState('') // 사용자가 입력한 인증번호
    const [codeError, setCodeError] = useState('') // 인증번호 확인 실패 안내 (틀림, 만료, 잠김)
    const [secondsLeft, setSecondsLeft] = useState(0) // "다시 받기"를 누를 수 있게 될 때까지 남은 초
    const [error, setError] = useState('')
    const [submitting, setSubmitting] = useState(false)
    const [completed, setCompleted] = useState(false) // 가입을 마쳤는지

    const touch = (field: keyof typeof touched) =>
        setTouched((prev) => ({ ...prev, [field]: true }))

    // 1초마다 남은 시간을 줄임
    useEffect(() => {
        if (secondsLeft <= 0) return
        const timer = setTimeout(() => setSecondsLeft((s) => s - 1), 1000)
        return () => clearTimeout(timer)
    }, [secondsLeft])

    const emailError = validateEmail(email)
    const confirmError = validatePasswordConfirm(password, passwordConfirm)
    const current = verification?.email === email ? verification : null
    const stage = current?.stage
    const signupToken = current?.stage === 'verified' ? current.signupToken : null
    const verified = !!signupToken
    const codeSent = stage === 'sent' || stage === 'verifying'

    // 입력칸 위 라벨 옆에 보여 줄 안내 (이메일 칸은 한 번 떠난 뒤부터)
    let emailHint: Hint | null = null
    if (verified) {
        emailHint = { text: '이메일 인증이 완료되었습니다', tone: 'ok' }
    } else if (current?.stage === 'sendFailed') {
        emailHint = { text: current.message, tone: 'error' }
    } else if (stage === 'sending') {
        emailHint = { text: '인증번호를 보내는 중...', tone: 'muted' }
    } else if (codeSent) {
        emailHint = { text: '인증번호를 입력해 주세요', tone: 'muted' }
    } else if (touched.email && email !== '' && emailError) {
        // 비어 있는 칸은 지나가기만 해도 빨갛게 되면 보기 안 좋아서, 값을 입력한 뒤부터 오류를 보여 줌
        emailHint = { text: emailError, tone: 'error' }
    } else if (touched.email && email !== '') {
        emailHint = { text: '이메일 인증을 해 주세요', tone: 'muted' }
    }

    // 인증번호 창 안에 보여 줄 안내: 결과가 창 안에서 바로 보이게 함
    let modalMessage: Hint = { text: '메일로 받은 6자리 숫자를 5분 안에 입력해 주세요', tone: 'muted' }
    if (verified) {
        modalMessage = { text: '이메일 인증이 완료되었습니다.', tone: 'ok' }
    } else if (stage === 'sending') {
        modalMessage = { text: '인증번호를 보내는 중...', tone: 'muted' }
    } else if (stage === 'verifying') {
        modalMessage = { text: '확인 중...', tone: 'muted' }
    } else if (current?.stage === 'sendFailed') {
        modalMessage = { text: current.message, tone: 'error' }
    } else if (codeError) {
        modalMessage = { text: codeError, tone: 'error' }
    }

    const passwordHint: Hint | null =
        touched.password && password !== '' && !isPasswordValid(password)
            ? { text: PASSWORD_HINT, tone: 'error' }
            : null
    const confirmHint: Hint | null =
        touched.passwordConfirm && passwordConfirm !== '' && confirmError
            ? { text: confirmError, tone: 'error' }
            : null
    // 화면에서도 인증 전에는 가입을 막지만, 최종 확인은 서버가 함
    const canSubmit = verified && isPasswordValid(password) && !confirmError && !submitting

    const handleSendCode = async () => {
        const target = email // 요청 중에 입력이 바뀌어도 어떤 이메일의 결과인지 알 수 있게 보관
        setError('')
        setCode('')
        setCodeError('')
        setVerification({ email: target, stage: 'sending' })
        try {
            await sendEmailCode(target)
            setVerification({ email: target, stage: 'sent' })
            setSecondsLeft(RESEND_SECONDS)
            setModalOpen(true) // 발송에 성공했을 때만 번호 입력 창을 연다
        } catch (err) {
            setVerification({ email: target, stage: 'sendFailed', message: getErrorMessage(err) })
        }
    }

    const handleVerifyCode = async () => {
        const target = email
        setCodeError('')
        setVerification({ email: target, stage: 'verifying' })
        try {
            const signupToken = await verifyEmailCode(target, code)
            if (!signupToken) {
                setCodeError('가입 인증 토큰을 받지 못했습니다. 다시 인증해 주세요.')
                setVerification({ email: target, stage: 'sent' })
                return
            }
            setCode('')
            setVerification({ email: target, stage: 'verified', signupToken })
        } catch (err) {
            setCodeError(getErrorMessage(err))
            setVerification({ email: target, stage: 'sent' }) // 다시 입력할 수 있게 입력칸을 유지
        }
    }

    // 인증을 마친 뒤 이메일을 바꾸고 싶을 때: 인증 상태를 풀어서 입력칸을 다시 연다
    const handleChangeEmail = () => {
        setVerification(null)
        setCode('')
        setCodeError('')
        setSecondsLeft(0)
    }

    const handleSubmit = async (e: SyntheticEvent) => {
        e.preventDefault()
        if (!canSubmit || !signupToken) return
        setError('')
        setSubmitting(true)
        try {
            await signup({ email, password, signupToken })
            setVerification(null)
            setCompleted(true) // 가입이 끝나면 완료 안내를 보여 주고, 로그인이나 홈으로 이동할 수 있게 함
        } catch (err) {
            // 인증이 만료된 경우 같은 이메일로 인증번호를 다시 받을 수 있게 한다.
            if (isAxiosError(err) && err.response?.status === 400) {
                handleChangeEmail()
            }
            setError(getErrorMessage(err)) // 인증 시간이 지난 경우, 동시에 같은 이메일로 가입된 경우 등 서버가 최종 판단한 오류
        } finally {
            setSubmitting(false)
        }
    }

    // 이메일 칸 안쪽 오른쪽 버튼: 인증 전 "인증번호 받기" → 발송 후 "인증번호 입력"(창을 닫았을 때 다시 열기) → 인증 후 "이메일 변경"
    let emailButton
    if (verified) {
        emailButton = (
            <button type="button" className="auth-inline-button" onClick={handleChangeEmail} disabled={submitting}>
                이메일 변경
            </button>
        )
    } else if (codeSent) {
        emailButton = (
            <button type="button" className="auth-inline-button" onClick={() => setModalOpen(true)}>
                인증번호 입력
            </button>
        )
    } else {
        emailButton = (
            <button
                type="button"
                className="auth-inline-button"
                onClick={handleSendCode}
                disabled={!!emailError || stage === 'sending'}
            >
                인증번호 받기
            </button>
        )
    }

    if (completed) {
        return (
            <div className="auth-form auth-complete">
                <h1>가입이 완료되었습니다</h1>
                <p>
                    <strong>{email}</strong> 계정이 만들어졌습니다.
                    <br />
                    로그인하고 가격 알림을 받아 보세요.
                </p>
                <Link to="/login" className="auth-submit auth-link-button">로그인하기</Link>
                <Link to="/" className="auth-link-button auth-link-secondary">홈으로 가기</Link>
            </div>
        )
    }

    return (
        <form className="auth-form" onSubmit={handleSubmit} noValidate>
            <h1>회원가입</h1>

            <div className="auth-field">
                <div className="auth-label-row">
                    <label htmlFor="auth-email">이메일</label>
                    {emailHint && <span className={`auth-hint ${emailHint.tone}`}>{emailHint.text}</span>}
                </div>
                <div className="auth-input-wrap">
                    <input
                        id="auth-email"
                        className={`auth-input auth-input--button${emailHint?.tone === 'error' ? ' invalid' : ''}`}
                        type="email"
                        autoComplete="email"
                        placeholder="example@email.com"
                        value={email}
                        onChange={(e) => setEmail(e.target.value.trim())}
                        onBlur={() => touch('email')}
                        disabled={verified}
                    />
                    {emailButton}
                </div>
            </div>

            <div className="auth-field">
                <div className="auth-label-row">
                    <label htmlFor="auth-password">비밀번호</label>
                    {passwordHint && <span className={`auth-hint ${passwordHint.tone}`}>{passwordHint.text}</span>}
                </div>
                <input
                    id="auth-password"
                    className={`auth-input${passwordHint ? ' invalid' : ''}`}
                    type="password"
                    autoComplete="new-password"
                    placeholder="비밀번호 입력"
                    value={password}
                    onChange={(e) => setPassword(e.target.value)}
                    onBlur={() => touch('password')}
                />
            </div>

            <div className="auth-field">
                <div className="auth-label-row">
                    <label htmlFor="auth-password-confirm">비밀번호 확인</label>
                    {confirmHint && <span className={`auth-hint ${confirmHint.tone}`}>{confirmHint.text}</span>}
                </div>
                <input
                    id="auth-password-confirm"
                    className={`auth-input${confirmHint ? ' invalid' : ''}`}
                    type="password"
                    autoComplete="new-password"
                    placeholder="비밀번호 재입력"
                    value={passwordConfirm}
                    onChange={(e) => setPasswordConfirm(e.target.value)}
                    onBlur={() => touch('passwordConfirm')}
                />
            </div>

            <button type="submit" className="auth-submit" disabled={!canSubmit}>
                가입하기
            </button>
            {error && <p className="auth-hint error auth-error">{error}</p>}
            <div className="auth-alt">
                <span>이미 가입하셨나요?</span>
                <Link to="/login" className="auth-alt-link">로그인하기</Link>
            </div>

            {modalOpen && (
                <EmailCodeModal
                    email={email}
                    code={code}
                    onCodeChange={(value) => {
                        setCode(value)
                        setCodeError('')
                    }}
                    message={modalMessage}
                    verified={verified}
                    busy={stage === 'sending' || stage === 'verifying'}
                    secondsLeft={secondsLeft}
                    onVerify={handleVerifyCode}
                    onResend={handleSendCode}
                    onClose={() => setModalOpen(false)}
                />
            )}
        </form>
    )
}
