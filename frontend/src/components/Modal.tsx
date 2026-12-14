import { useEffect, useId, useRef } from 'react'
import type { ReactNode } from 'react'

interface Props {
    title: string
    onClose: () => void
    children: ReactNode
}

// 공통 모달 창: 제목, 닫기(X) 버튼, 본문 자리만 제공하고 내용은 호출하는 쪽이 채움
// 브라우저 기본 <dialog>를 모달로 열어서, 뒤 화면이 어두워지고 Esc로 닫히며 포커스가 창 안에 머무는 동작을 따로 만들지 않음
// 안에서 닫을 때는 onClose를 부르면 됨 (부모가 이 컴포넌트를 없애면 창이 닫힘)
export default function Modal({ title, onClose, children }: Props) {
    const dialogRef = useRef<HTMLDialogElement>(null)
    const pressedOnBackdrop = useRef(false)
    const titleId = useId()

    useEffect(() => {
        const dialog = dialogRef.current
        if (dialog && !dialog.open) dialog.showModal()
        dialog?.focus() // 처음에 닫기(X) 버튼에 포커스 테두리가 생기지 않게 창 자체로 옮김 (입력칸이 있으면 그쪽에서 다시 포커스함)
    }, [])

    return (
        <dialog
            ref={dialogRef}
            className="modal"
            tabIndex={-1}
            aria-labelledby={titleId}
            onClose={onClose} // Esc로 닫을 때도 이 이벤트가 발생함
            onMouseDown={(e) => {
                // 어디서 눌렀는지 기억: 창 안에서 드래그를 시작해 바깥에서 놓은 경우를 "바깥 클릭"으로 보지 않기 위함
                pressedOnBackdrop.current = e.target === dialogRef.current
            }}
            onClick={(e) => {
                // 누른 곳과 뗀 곳이 모두 창 바깥(어두운 배경)일 때만 닫음
                if (pressedOnBackdrop.current && e.target === dialogRef.current) onClose()
            }}
        >
            <div className="modal-header">
                <h2 id={titleId} className="modal-title">{title}</h2>
                <button type="button" className="modal-close" aria-label="닫기" onClick={onClose}>
                    ×
                </button>
            </div>
            <div className="modal-body">{children}</div>
        </dialog>
    )
}
