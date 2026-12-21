// 로그인, 회원가입 요청값
import client from "./client.ts";

export interface Credentials {
    email: string
    password: string
}

// 로그인 응답
export interface LoginResponse {
    accessToken: string
}


// 내 정보 응답
export interface Me {
    email: string
}

interface SignupRequest extends Credentials {
    signupToken: string
}

export const signup = (data: SignupRequest) => client.post('/auth/signup', data)

// 인증번호 발송: 이미 가입된 이메일이면 서버가 409로 거부하고 메일을 보내지 않음
export const sendEmailCode = (email: string) => client.post('/auth/send-code', { email })

// 인증에 성공하면 해당 이메일의 가입 요청에 사용할 토큰을 받는다.
export async function verifyEmailCode(email: string, code: string): Promise<string> {
    const res = await client.post<{ signupToken: string }>('/auth/verify-code', { email, code })
    return res.data.signupToken
}

// 로그인: 성공하면 서버가 JWT를 내려줌
export async function login(data: Credentials): Promise<LoginResponse> {
    const res = await client.post<LoginResponse>('/auth/login', data)
    return res.data
}

// 내 정보 조회
export async function getMe(): Promise<Me> {
    const res = await client.get<Me>('/users/me')
    return res.data
}


// 회원 탈퇴: 비밀번호를 다시 확인한 뒤 계정, 찜, 알림 기록을 삭제함 (DELETE는 본문을 data로 보내야 함)
export const deleteAccount = (password: string) => client.delete('/account', { data: { password } })


// 비밀번호 재설정 1단계: 인증번호 발송 (가입된 이메일인지와 상관없이 항상 같은 성공 응답을 받음)
export const sendResetCode = (email: string) => client.post('/auth/password-reset/send-code', { email })

// 비밀번호 재설정 2단계: 인증번호 확인. 맞으면 3단계에서 쓸 일회용 토큰을 돌려줌
export async function verifyResetCode(email: string, code: string): Promise<string> {
    const res = await client.post<{ resetToken: string }>('/auth/password-reset/verify-code', { email, code })
    return res.data.resetToken
}

// 비밀번호 재설정 3단계: 2단계에서 받은 토큰과 새 비밀번호를 보냄
export const resetPassword = (email: string, resetToken: string, newPassword: string) =>
    client.post('/auth/password-reset', { email, resetToken, newPassword })
