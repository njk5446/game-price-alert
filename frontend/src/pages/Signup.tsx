import { useRef, useState } from 'react'
import type { SyntheticEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { checkEmail, signup } from '../api/auth'
import { getErrorMessage } from '../api/client'
import {
    isPasswordValid,
    validateEmail,
    validatePasswordConfirm,
} from '../auth/validation'

// 이메일 중복 확인 결과
type CheckStatus = 'checking' | 'available' | 'taken' | 'error'

// 입력칸 오른쪽에 작게 보여 주는 안내 문구 (tone은 index.css의 .signup-hint 색 구분)
type Tone = 'muted' | 'ok' | 'error'
interface Hint {
    text: string
    tone: Tone
}

const CHECK_MESSAGES: Record<CheckStatus, Hint> = {
    checking: { text: '확인 중...', tone: 'muted' },
    available: { text: '사용할 수 있는 이메일입니다', tone: 'ok' },
    taken: { text: '이미 가입된 이메일입니다', tone: 'error' },
    error: { text: '확인에 실패했습니다. 잠시 후 다시 시도해 주세요', tone: 'error' },
}

const PASSWORD_HINT = '비밀번호는 8~64자이며 영문, 숫자, 특수문자를 모두 포함해야 합니다 (한글·공백 불가)'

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
    // 어떤 이메일을 확인한 결과인지 함께 보관: 확인 뒤 이메일을 고치면 결과가 자동으로 무효가 됨
    const [emailCheck, setEmailCheck] = useState<{ email: string; status: CheckStatus } | null>(null)
    const [error, setError] = useState('')
    const [submitting, setSubmitting] = useState(false)
    const navigate = useNavigate()

    const touch = (field: keyof typeof touched) =>
        setTouched((prev) => ({ ...prev, [field]: true }))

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
    const checkStatus = emailCheck?.email === email ? emailCheck.status : null

    // 각 입력칸 오른쪽에 보여 줄 안내 (칸을 한 번 떠난 뒤부터)
    let emailHint: Hint | null = null
    if (touched.email && emailError) {
        emailHint = { text: emailError, tone: 'error' }
    } else if (checkStatus) {
        emailHint = CHECK_MESSAGES[checkStatus]
    } else if (touched.email) {
        emailHint = { text: '이메일 중복 확인을 해 주세요', tone: 'muted' }
    }
    const passwordHint: Hint | null =
        touched.password && !isPasswordValid(password) ? { text: PASSWORD_HINT, tone: 'error' } : null
    const confirmHint: Hint | null =
        touched.passwordConfirm && confirmError ? { text: confirmError, tone: 'error' } : null
    const canSubmit =
        !emailError && checkStatus === 'available' && isPasswordValid(password) && !confirmError && !submitting

    const handleCheckEmail = async () => {
        const target = email // 요청 중에 입력이 바뀌어도 어떤 이메일의 결과인지 알 수 있게 보관
        setEmailCheck({ email: target, status: 'checking' })
        try {
            const { available } = await checkEmail(target)
            setEmailCheck({ email: target, status: available ? 'available' : 'taken' })
        } catch {
            setEmailCheck({ email: target, status: 'error' })
        }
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
            setError(getErrorMessage(err)) // 동시에 같은 이메일로 가입된 경우(409) 등 서버가 최종 판단한 오류
        } finally {
            setSubmitting(false)
        }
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
                                autoFocus
                            />
                            <button type="button" aria-label="도메인 목록에서 선택" onClick={handleBackToList}>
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
                        >
                            <option value="">도메인 선택</option>
                            {DOMAINS.map((d) => (
                                <option key={d} value={d}>{d}</option>
                            ))}
                            <option value={DIRECT}>직접 입력</option>
                        </select>
                    )}
                    <button
                        type="button"
                        onClick={handleCheckEmail}
                        disabled={!!emailError || checkStatus === 'checking'}
                    >
                        중복 확인
                    </button>
                </div>
                {emailHint && <span className={`signup-hint ${emailHint.tone}`}>{emailHint.text}</span>}
            </div>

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
