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

// 이메일 중복 확인 응답
export interface CheckEmailResponse {
    available: boolean // true면 가입에 사용할 수 있는 이메일
}

// 회원가입
export const signup = (data: Credentials) => client.post('/auth/signup', data)

// 이메일 중복 확인: 가입 화면의 버튼용 (참고용이며 최종 판단은 가입 요청 때 서버가 함)
export async function checkEmail(email: string): Promise<CheckEmailResponse> {
    const res = await client.post<CheckEmailResponse>('/auth/check-email', { email })
    return res.data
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

// 로그아웃
export async function logout(): Promise<void> {
    await client.post('/auth/logout')
}
