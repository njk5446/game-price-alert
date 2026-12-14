// 입력칸 라벨 옆이나 모달 안에 작게 보여 주는 안내 문구
// tone은 index.css의 .auth-hint, .modal-message 색 구분 (muted: 일반 안내, ok: 성공, error: 오류)
export type Tone = 'muted' | 'ok' | 'error'

export interface Hint {
    text: string
    tone: Tone
}
