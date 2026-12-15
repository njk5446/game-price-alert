import { useEffect, useState } from 'react'
import type { SyntheticEvent } from 'react'
import { Link } from 'react-router-dom'
import { resetPassword, sendResetCode, verifyResetCode } from '../api/auth'
import { getErrorMessage } from '../api/client'
import { isPasswordValid, validateEmail, validatePasswordConfirm } from '../auth/validation'

// 진행 단계: 이메일 입력 → 인증번호 입력 → 새 비밀번호 입력 → 완료
type Step = 'email' | 'code' | 'password' | 'done'

const PASSWORD_HINT = '8~64자, 영문·숫자·특수문자를 모두 포함 (한글·공백 불가)'

// 서버의 재발송 간격(30초)과 맞춤 (최종 제한은 서버가 함)
const RESEND_SECONDS = 30

export default function ForgotPassword() {
    const [step, setStep] = useState<Step>('email')
    const [email, setEmail] = useState('')
    const [code, setCode] = useState('')
    // 인증번호를 맞힌 사람에게만 서버가 주는 일회용 토큰: 화면에 보여 주지 않고 3단계 요청에만 사용
    const [resetToken, setResetToken] = useState('')
    const [password, setPassword] = useState('')
    const [passwordConfirm, setPasswordConfirm] = useState('')
    const [error, setError] = useState('')
    const [notice, setNotice] = useState('') // 발송 안내
    const [submitting, setSubmitting] = useState(false)
    const [secondsLeft, setSecondsLeft] = useState(0)

    useEffect(() => {
        if (secondsLeft <= 0) return
        const timer = setTimeout(() => setSecondsLeft((s) => s - 1), 1000)
        return () => clearTimeout(timer)
    }, [secondsLeft])

    const emailError = validateEmail(email)
    const confirmError = validatePasswordConfirm(password, passwordConfirm)

    // 1단계: 인증번호 받기. 서버는 가입 여부와 상관없이 같은 응답을 주므로 문구도 가입 여부를 말하지 않음
    const handleSendCode = async () => {
        setError('')
        setNotice('')
        setSubmitting(true)
        try {
            await sendResetCode(email)
            setCode('')
            setSecondsLeft(RESEND_SECONDS)
            setNotice('가입된 이메일이라면 인증번호를 보냈습니다. 메일에 적힌 6자리 숫자를 5분 안에 입력해 주세요.')
            setStep('code')
        } catch (err) {
            setError(getErrorMessage(err))
        } finally {
            setSubmitting(false)
        }
    }

    // 2단계: 인증번호 확인. 맞으면 토큰을 받아 보관
    const handleVerifyCode = async () => {
        setError('')
        setSubmitting(true)
        try {
            setResetToken(await verifyResetCode(email, code))
            setNotice('')
            setStep('password')
        } catch (err) {
            setError(getErrorMessage(err))
        } finally {
            setSubmitting(false)
        }
    }

    // 3단계: 새 비밀번호 저장
    const handleReset = async (e: SyntheticEvent) => {
        e.preventDefault()
        if (!isPasswordValid(password) || confirmError) return
        setError('')
        setSubmitting(true)
        try {
            await resetPassword(email, resetToken, password)
            setStep('done')
        } catch (err) {
            setError(getErrorMessage(err)) // 인증 시간이 지났거나 이미 사용된 경우: 처음부터 다시 진행해야 함
        } finally {
            setSubmitting(false)
        }
    }

    if (step === 'done') {
        return (
            <div className="auth-form auth-complete">
                <h1>비밀번호가 변경되었습니다</h1>
                <p>새 비밀번호로 로그인해 주세요.</p>
                <Link to="/login" className="auth-submit auth-link-button">로그인하기</Link>
            </div>
        )
    }

    return (
        <form
            className="auth-form"
            noValidate
            onSubmit={(e) => {
                e.preventDefault()
                if (submitting) return
                if (step === 'email' && !emailError) handleSendCode()
                else if (step === 'code' && code.length === 6) handleVerifyCode()
                else if (step === 'password') handleReset(e)
            }}
        >
            <h1>비밀번호 재설정</h1>

            <div className="auth-field">
                <div className="auth-label-row">
                    <label htmlFor="reset-email">이메일</label>
                </div>
                <input
                    id="reset-email"
                    className="auth-input"
                    type="email"
                    autoComplete="email"
                    placeholder="example@email.com"
                    value={email}
                    onChange={(e) => setEmail(e.target.value.trim())}
                    disabled={step !== 'email'}
                />
            </div>

            {step === 'email' && (
                <button type="submit" className="auth-submit" disabled={!!emailError || submitting}>
                    인증번호 받기
                </button>
            )}

            {step === 'code' && (
                <>
                    <div className="auth-field">
                        <div className="auth-label-row">
                            <label htmlFor="reset-code">인증번호</label>
                        </div>
                        <input
                            id="reset-code"
                            className="auth-input"
                            type="text"
                            inputMode="numeric"
                            autoComplete="one-time-code"
                            maxLength={6}
                            placeholder="인증번호 6자리"
                            value={code}
                            onChange={(e) => {
                                setCode(e.target.value.replace(/\D/g, '')) // 숫자만 입력되게 함
                                setError('')
                            }}
                            autoFocus
                        />
                    </div>
                    {notice && <p className="auth-hint muted">{notice}</p>}
                    <button type="submit" className="auth-submit" disabled={code.length !== 6 || submitting}>
                        인증 확인
                    </button>
                    <button
                        type="button"
                        className="modal-link"
                        onClick={handleSendCode}
                        disabled={secondsLeft > 0 || submitting}
                    >
                        {secondsLeft > 0 ? `인증번호 다시 받기 (${secondsLeft})` : '인증번호 다시 받기'}
                    </button>
                </>
            )}

            {step === 'password' && (
                <>
                    <p className="auth-hint ok">이메일 인증이 완료되었습니다. 새 비밀번호를 입력해 주세요.</p>
                    <div className="auth-field">
                        <div className="auth-label-row">
                            <label htmlFor="reset-password">새 비밀번호</label>
                            {password !== '' && !isPasswordValid(password) && (
                                <span className="auth-hint error">{PASSWORD_HINT}</span>
                            )}
                        </div>
                        <input
                            id="reset-password"
                            className="auth-input"
                            type="password"
                            autoComplete="new-password"
                            placeholder="새 비밀번호 입력"
                            value={password}
                            onChange={(e) => setPassword(e.target.value)}
                            autoFocus
                        />
                    </div>
                    <div className="auth-field">
                        <div className="auth-label-row">
                            <label htmlFor="reset-password-confirm">새 비밀번호 확인</label>
                            {passwordConfirm !== '' && confirmError && (
                                <span className="auth-hint error">{confirmError}</span>
                            )}
                        </div>
                        <input
                            id="reset-password-confirm"
                            className="auth-input"
                            type="password"
                            autoComplete="new-password"
                            placeholder="새 비밀번호 재입력"
                            value={passwordConfirm}
                            onChange={(e) => setPasswordConfirm(e.target.value)}
                        />
                    </div>
                    <button
                        type="submit"
                        className="auth-submit"
                        disabled={!isPasswordValid(password) || !!confirmError || submitting}
                    >
                        비밀번호 변경
                    </button>
                </>
            )}

            {error && <p className="auth-hint error auth-error">{error}</p>}
            <div className="auth-alt">
                <Link to="/login" className="auth-alt-link">로그인으로 돌아가기</Link>
            </div>
        </form>
    )
}
