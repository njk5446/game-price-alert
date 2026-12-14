import { useEffect, useRef } from 'react'
import type { Hint } from '../auth/hint'

interface Props {
    email: string
    code: string
    onCodeChange: (code: string) => void
    message: Hint // 창 안에 보여 줄 안내 (성공, 실패, 진행 중)
    verified: boolean // 인증이 끝났는지 (끝나면 입력칸을 감추고 닫기 버튼만 보여 줌)
    busy: boolean // 인증번호를 보내거나 확인하는 중 (버튼 중복 클릭 방지)
    secondsLeft: number // 다시 받기를 누를 수 있게 될 때까지 남은 초
    onVerify: () => void
    onResend: () => void
    onClose: () => void
}

// 이메일 인증번호 입력 모달
// 브라우저 기본 <dialog>를 모달로 열어서, 뒤 화면이 어두워지고 Esc로 닫히며 포커스가 창 안에 머무는 동작을 따로 만들지 않음
export default function EmailCodeModal({
    email,
    code,
    onCodeChange,
    message,
    verified,
    busy,
    secondsLeft,
    onVerify,
    onResend,
    onClose,
}: Props) {
    const dialogRef = useRef<HTMLDialogElement>(null)
    const codeInputRef = useRef<HTMLInputElement>(null)
    const pressedOnBackdrop = useRef(false)

    useEffect(() => {
        const dialog = dialogRef.current
        if (dialog && !dialog.open) dialog.showModal()
        codeInputRef.current?.focus() // 열리자마자 바로 번호를 입력할 수 있게 함
    }, [])

    // close()를 부르면 dialog의 close 이벤트가 발생해서 부모의 onClose가 실행됨 (Esc로 닫을 때도 마찬가지)
    const close = () => dialogRef.current?.close()

    return (
        <dialog
            ref={dialogRef}
            className="modal"
            aria-labelledby="email-code-title"
            onClose={onClose}
            onMouseDown={(e) => {
                // 어디서 눌렀는지 기억: 창 안에서 드래그를 시작해 바깥에서 놓은 경우를 "바깥 클릭"으로 보지 않기 위함
                pressedOnBackdrop.current = e.target === dialogRef.current
            }}
            onClick={(e) => {
                // 누른 곳과 뗀 곳이 모두 창 바깥(어두운 배경)일 때만 닫음
                if (pressedOnBackdrop.current && e.target === dialogRef.current) close()
            }}
        >
            <div className="modal-header">
                <h2 id="email-code-title" className="modal-title">이메일 인증</h2>
                <button type="button" className="modal-close" aria-label="닫기" onClick={close}>
                    ×
                </button>
            </div>

            <div className="modal-body">
                {!verified && (
                    <>
                        <p className="modal-desc">
                            <strong>{email}</strong>로 인증번호를 보냈습니다. 메일에 적힌 6자리 숫자를 입력해 주세요.
                        </p>
                        <div className="auth-input-wrap">
                            <input
                                ref={codeInputRef}
                                className="auth-input auth-input--button"
                                type="text"
                                inputMode="numeric"
                                autoComplete="one-time-code"
                                maxLength={6}
                                placeholder="인증번호 6자리"
                                value={code}
                                onChange={(e) => onCodeChange(e.target.value.replace(/\D/g, ''))} // 숫자만 입력되게 함
                                onKeyDown={(e) => {
                                    if (e.key === 'Enter' && code.length === 6 && !busy) onVerify()
                                }}
                            />
                            <button
                                type="button"
                                className="auth-inline-button"
                                onClick={onVerify}
                                disabled={code.length !== 6 || busy}
                            >
                                인증 확인
                            </button>
                        </div>
                    </>
                )}

                <p className={`modal-message ${message.tone}`} role="status">
                    {message.text}
                </p>

                {verified ? (
                    <button type="button" className="auth-submit" onClick={close}>
                        닫기
                    </button>
                ) : (
                    <button
                        type="button"
                        className="modal-link"
                        onClick={onResend}
                        disabled={secondsLeft > 0 || busy}
                    >
                        {secondsLeft > 0 ? `인증번호 다시 받기 (${secondsLeft})` : '인증번호 다시 받기'}
                    </button>
                )}
            </div>
        </dialog>
    )
}
