// 회원가입 입력 검증: 서버(SignUpRequest)와 같은 규칙을 화면에서 미리 보여 주기 위한 것
// 최종 판단은 서버가 하므로, 서버 규칙이 바뀌면 여기도 같이 고쳐야 함

// 이메일 오류 문구를 돌려줌 (null이면 통과)
// 서버의 @Email보다 느슨하게 형식만 확인: 정확한 판단은 서버가 함
export function validateEmail(email: string): string | null {
    if (email.trim() === '') return '이메일을 입력해 주세요'
    if (email.length > 255) return '이메일은 255자 이하여야 합니다'
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) return '올바른 이메일 형식이 아닙니다'
    return null
}

// 비밀번호 규칙 한 줄: 입력하는 동안 어떤 규칙을 만족했는지 보여 주기 위함
export interface PasswordRule {
    label: string
    passed: boolean
}

export function checkPasswordRules(password: string): PasswordRule[] {
    return [
        { label: '8~64자', passed: password.length >= 8 && password.length <= 64 },
        { label: '영문 포함', passed: /[A-Za-z]/.test(password) },
        { label: '숫자 포함', passed: /\d/.test(password) },
        { label: '특수문자 포함', passed: /[^A-Za-z\d]/.test(password) },
        // 서버가 공백 제외 ASCII만 허용: 한글은 글자당 3바이트라 BCrypt 72바이트 한도를 넘을 수 있어서
        { label: '한글·공백 없이 영문, 숫자, 특수문자만', passed: /^[\x21-\x7E]*$/.test(password) },
    ]
}

// 모든 규칙을 만족하는지
export function isPasswordValid(password: string): boolean {
    return password !== '' && checkPasswordRules(password).every((rule) => rule.passed)
}

// 비밀번호 확인 오류 문구 (null이면 통과)
export function validatePasswordConfirm(password: string, confirm: string): string | null {
    if (confirm === '') return '비밀번호를 한 번 더 입력해 주세요'
    if (password !== confirm) return '비밀번호가 일치하지 않습니다'
    return null
}