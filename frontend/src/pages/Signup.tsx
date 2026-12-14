import { useEffect, useRef, useState } from 'react'
import type { SyntheticEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { sendEmailCode, signup, verifyEmailCode } from '../api/auth'
import { getErrorMessage } from '../api/client'
import {
    isPasswordValid,
    validateEmail,
    validatePasswordConfirm,
} from '../auth/validation'

// 이메일 인증 진행 단계
// sendFailed: 발송이 거부됨 (이미 가입된 이메일, 너무 잦은 요청, 메일 서버 오류 등) - 서버가 준 안내 문구를 보여 줌
type Stage = 'sending' | 'sent' | 'verifying' | 'verified' | 'sendFailed'

interface Verification {
    email: string
    stage: Stage
    message?: string // sendFailed일 때 서버 안내 문구
}

// 입력칸 오른쪽에 작게 보여 주는 안내 문구 (tone은 index.css의 .signup-hint 색 구분)
type Tone = 'muted' | 'ok' | 'error'
interface Hint {
    text: string
    tone: Tone
}

const PASSWORD_HINT = '비밀번호는 8~64자이며 영문, 숫자, 특수문자를 모두 포함해야 합니다 (한글·공백 불가)'

// 서버의 재발송 간격(30초)과 맞춤: 이 시간 동안 "다시 받기"를 막아 불필요한 429 오류를 피함 (최종 제한은 서버가 함)
const RESEND_SECONDS = 30

// 자주 쓰는 이메일 도메인 (그 밖은 직접 입력)
const DOMAINS = [
    'naver.com',
    'gmail.com',
    'daum.net',
    'hanmail.net',
    'kakao.com',
    'nate.com',
    'icloud.com',
    'outlook.com',
    'hotmail.com',
]
const DIRECT = 'direct' // 드롭다운에서 "직접 입력"을 고른 상태

export default function Signup() {
    const [emailId, setEmailId] = useState('') // @ 앞부분
    const [domainChoice, setDomainChoice] = useState('') // 드롭다운 선택값 ('' = 아직 안 고름)
    const [customDomain, setCustomDomain] = useState('') // 직접 입력한 도메인
    const [password, setPassword] = useState('')
    const [passwordConfirm, setPasswordConfirm] = useState('')
    // 입력칸을 한 번 떠난 뒤부터 오류를 보여 주기 위한 표시 (처음부터 빨간 오류가 가득하지 않게)
    const [touched, setTouched] = useState({ email: false, password: false, passwordConfirm: false })
    // 어떤 이메일의 인증 상태인지 함께 보관: 인증 전에 이메일을 고치면 상태가 자동으로 무효가 됨
    const [verification, setVerification] = useState<Verification | null>(null)
    const [code, setCode] = useState('') // 사용자가 입력한 인증번호
    const [codeError, setCodeError] = useState('') // 인증번호 확인 실패 안내 (틀림, 만료, 횟수 초과)
    const [secondsLeft, setSecondsLeft] = useState(0) // "다시 받기"를 누를 수 있게 될 때까지 남은 초
    const [error, setError] = useState('')
    const [submitting, setSubmitting] = useState(false)
    const navigate = useNavigate()

    const touch = (field: keyof typeof touched) =>
        setTouched((prev) => ({ ...prev, [field]: true }))

    // 1초마다 남은 시간을 줄임
    useEffect(() => {
        if (secondsLeft <= 0) return
        const timer = setTimeout(() => setSecondsLeft((s) => s - 1), 1000)
        return () => clearTimeout(timer)
    }, [secondsLeft])

    // 직접 입력 상태에서 ▾를 누르면 드롭다운으로 돌아가고, 돌아온 드롭다운을 바로 펼치기 위한 표시
    const reopenListRef = useRef(false)
    const handleBackToList = () => {
        reopenListRef.current = true
        setDomainChoice('')
        setCustomDomain('')
    }

    const domain = domainChoice === DIRECT ? customDomain : domainChoice
    // 둘 다 비어 있으면 빈 값으로 두어서 "이메일을 입력해 주세요"가 나오게 함
    const email = emailId === '' && domain === '' ? '' : `${emailId}@${domain}`
    const emailError = validateEmail(email)
    const confirmError = validatePasswordConfirm(password, passwordConfirm)
    const stage = verification?.email === email ? verification.stage : null
    const verified = stage === 'verified'
    const codeSent = stage === 'sent' || stage === 'verifying'

    // 각 입력칸 오른쪽에 보여 줄 안내 (이메일 칸은 한 번 떠난 뒤부터)
    let emailHint: Hint | null = null
    if (verified) {
        emailHint = { text: '이메일 인증이 완료되었습니다', tone: 'ok' }
    } else if (stage === 'sendFailed') {
        emailHint = { text: verification?.message ?? '인증번호를 보내지 못했습니다', tone: 'error' }
    } else if (stage === 'sending') {
        emailHint = { text: '인증번호를 보내는 중...', tone: 'muted' }
    } else if (codeSent) {
        emailHint = { text: '인증번호를 보냈습니다', tone: 'ok' }
    } else if (touched.email && emailError) {
        emailHint = { text: emailError, tone: 'error' }
    } else if (touched.email) {
        emailHint = { text: '이메일 인증을 해 주세요', tone: 'muted' }
    }

    let codeHint: Hint = { text: '메일로 받은 6자리 숫자를 5분 안에 입력해 주세요', tone: 'muted' }
    if (stage === 'verifying') {
        codeHint = { text: '확인 중...', tone: 'muted' }
    } else if (codeError) {
        codeHint = { text: codeError, tone: 'error' }
    }

    const passwordHint: Hint | null =
        touched.password && !isPasswordValid(password) ? { text: PASSWORD_HINT, tone: 'error' } : null
    const confirmHint: Hint | null =
        touched.passwordConfirm && confirmError ? { text: confirmError, tone: 'error' } : null
    // 화면에서도 인증 전에는 가입을 막지만, 최종 확인은 서버가 함
    const canSubmit = verified && isPasswordValid(password) && !confirmError && !submitting

    const handleSendCode = async () => {
        const target = email // 요청 중에 입력이 바뀌어도 어떤 이메일의 결과인지 알 수 있게 보관
        setCode('')
        setCodeError('')
        setVerification({ email: target, stage: 'sending' })
        try {
            await sendEmailCode(target)
            setVerification({ email: target, stage: 'sent' })
            setSecondsLeft(RESEND_SECONDS)
        } catch (err) {
            setVerification({ email: target, stage: 'sendFailed', message: getErrorMessage(err) })
        }
    }

    const handleVerifyCode = async () => {
        const target = email
        setCodeError('')
        setVerification({ email: target, stage: 'verifying' })
        try {
            await verifyEmailCode(target, code)
            setVerification({ email: target, stage: 'verified' })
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
        if (!canSubmit) return
        setError('')
        setSubmitting(true)
        try {
            await signup({ email, password })
            navigate('/login') // 가입이 끝나면 로그인 화면으로
        } catch (err) {
            setError(getErrorMessage(err)) // 인증 시간이 지난 경우, 동시에 같은 이메일로 가입된 경우 등 서버가 최종 판단한 오류
        } finally {
            setSubmitting(false)
        }
    }

    // 이메일 줄의 버튼: 인증 전 "인증번호 받기" → 발송 후 "다시 받기" → 인증 후 "이메일 변경"
    let emailButton
    if (verified) {
        emailButton = (
            <button type="button" onClick={handleChangeEmail}>
                이메일 변경
            </button>
        )
    } else if (codeSent) {
        emailButton = (
            <button type="button" onClick={handleSendCode} disabled={secondsLeft > 0 || stage === 'verifying'}>
                {secondsLeft > 0 ? `다시 받기 (${secondsLeft})` : '다시 받기'}
            </button>
        )
    } else {
        emailButton = (
            <button type="button" onClick={handleSendCode} disabled={!!emailError || stage === 'sending'}>
                인증번호 받기
            </button>
        )
    }

    return (
        <form className="signup-form" onSubmit={handleSubmit} noValidate>
            <h1 style={{ textAlign: 'center' }}>회원가입</h1>

            <div className="signup-row">
                <div className="signup-field signup-field--email">
                    <input
                        type="text"
                        placeholder="이메일 아이디"
                        value={emailId}
                        onChange={(e) => setEmailId(e.target.value)}
                        onBlur={() => touch('email')}
                        disabled={verified}
                    />
                    <span>@</span>
                    {domainChoice === DIRECT ? (
                        // 직접 입력: 드롭다운 자리에 입력칸이 나타나고 바로 입력할 수 있음
                        <div className="signup-combo">
                            <input
                                type="text"
                                placeholder="직접 입력"
                                value={customDomain}
                                onChange={(e) => setCustomDomain(e.target.value)}
                                onBlur={() => touch('email')}
                                disabled={verified}
                                autoFocus
                            />
                            <button
                                type="button"
                                aria-label="도메인 목록에서 선택"
                                onClick={handleBackToList}
                                disabled={verified}
                            >
                                <svg width="10" height="6" viewBox="0 0 10 6" aria-hidden="true">
                                    <path d="M1 1l4 4 4-4" fill="none" stroke="currentColor" strokeWidth="1.5" />
                                </svg>
                            </button>
                        </div>
                    ) : (
                        <select
                            ref={(el) => {
                                // 화살표로 돌아온 경우에는 목록을 바로 펼쳐서 고를 수 있게 함
                                if (el && reopenListRef.current) {
                                    reopenListRef.current = false
                                    el.focus()
                                    try {
                                        el.showPicker()
                                    } catch {
                                        // 지원하지 않는 브라우저에서는 포커스만 둠
                                    }
                                }
                            }}
                            value={domainChoice}
                            onChange={(e) => setDomainChoice(e.target.value)}
                            onBlur={() => touch('email')}
                            disabled={verified}
                        >
                            <option value="">도메인 선택</option>
                            {DOMAINS.map((d) => (
                                <option key={d} value={d}>{d}</option>
                            ))}
                            <option value={DIRECT}>직접 입력</option>
                        </select>
                    )}
                    {emailButton}
                </div>
                {emailHint && <span className={`signup-hint ${emailHint.tone}`}>{emailHint.text}</span>}
            </div>

            {codeSent && (
                <div className="signup-row">
                    <div className="signup-field">
                        <input
                            type="text"
                            inputMode="numeric"
                            maxLength={6}
                            placeholder="인증번호 6자리"
                            value={code}
                            onChange={(e) => {
                                setCode(e.target.value.replace(/\D/g, '')) // 숫자만 입력되게 함
                                setCodeError('')
                            }}
                            onKeyDown={(e) => {
                                // 엔터는 가입 제출이 아니라 인증번호 확인으로 처리
                                if (e.key === 'Enter') {
                                    e.preventDefault()
                                    if (code.length === 6 && stage !== 'verifying') handleVerifyCode()
                                }
                            }}
                            autoFocus
                        />
                        <button
                            type="button"
                            onClick={handleVerifyCode}
                            disabled={code.length !== 6 || stage === 'verifying'}
                        >
                            확인
                        </button>
                    </div>
                    <span className={`signup-hint ${codeHint.tone}`}>{codeHint.text}</span>
                </div>
            )}

            <div className="signup-row">
                <div className="signup-field">
                    <input
                        type="password"
                        placeholder="비밀번호"
                        value={password}
                        onChange={(e) => setPassword(e.target.value)}
                        onBlur={() => touch('password')}
                    />
                </div>
                {passwordHint && <span className={`signup-hint ${passwordHint.tone}`}>{passwordHint.text}</span>}
            </div>

            <div className="signup-row">
                <div className="signup-field">
                    <input
                        type="password"
                        placeholder="비밀번호 확인"
                        value={passwordConfirm}
                        onChange={(e) => setPasswordConfirm(e.target.value)}
                        onBlur={() => touch('passwordConfirm')}
                    />
                </div>
                {confirmHint && <span className={`signup-hint ${confirmHint.tone}`}>{confirmHint.text}</span>}
            </div>

            <div style={{ textAlign: 'center' }}>
                <button type="submit" disabled={!canSubmit}>가입하기</button>
                {error && <p style={{ color: 'red' }}>{error}</p>}
                <p>
                    이미 계정이 있나요? <Link to="/login">로그인</Link>
                </p>
            </div>
        </form>
    )
}
