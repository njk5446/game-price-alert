import type { ReactNode } from 'react'

// 목록과 페이지에서 공통으로 쓰는 상태 화면 모음: 불러오는 중, 비어 있음, 오류

// 불러오는 중: 돌아가는 원과 글자
// overlay면 화면 전체를 흐리게 덮고 가운데에 보여 줌 (페이지를 통째로 불러올 때), 아니면 그 자리에 작게 보여 줌 (목록 아래 더 불러오기)
export function Loading({ label = '불러오는 중', overlay = false }: { label?: string; overlay?: boolean }) {
    const body = (
        <div className="status-loading" role="status">
            <span className="spinner" aria-hidden="true" />
            <span>{label}</span>
        </div>
    )
    if (!overlay) return body
    return <div className="loading-overlay">{body}</div>
}

// 목록이 처음 불러와지는 동안 카드 자리를 미리 잡아 두는 뼈대 화면 (내용이 들어올 모양을 보여 줘서 덜 기다리게 느껴지고, 화면이 덜 튐)
export function GameCardSkeletons({ count = 10 }: { count?: number }) {
    return (
        <ul className="game-grid" aria-hidden="true">
            {Array.from({ length: count }, (_, i) => (
                <li key={i}>
                    <div className="game-card skeleton-card">
                        <div className="skeleton-cover skeleton" />
                        <div className="game-card-info">
                            <span className="skeleton skeleton-line" />
                            <span className="skeleton skeleton-line short" />
                        </div>
                    </div>
                </li>
            ))}
        </ul>
    )
}

// 결과가 없을 때: 아이콘과 제목, 다음에 해 볼 일 안내 (action이 있으면 안내 아래에 버튼을 같은 상자 안에 둠)
export function EmptyState({ title, hint, action }: { title: string; hint?: ReactNode; action?: ReactNode }) {
    return (
        <div className="status-box" role="status">
            <svg width="40" height="40" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.6" strokeLinecap="round" aria-hidden="true">
                <circle cx="11" cy="11" r="7" />
                <path d="M20 20l-3.5-3.5M8.5 11h5" />
            </svg>
            <p className="status-title">{title}</p>
            {hint && <p className="status-hint">{hint}</p>}
            {action && <div className="status-action">{action}</div>}
        </div>
    )
}

// 불러오기에 실패했을 때: 이유와 다시 시도 버튼
export function ErrorState({ message, onRetry }: { message: string; onRetry?: () => void }) {
    return (
        <div className="status-box error" role="alert">
            <p className="status-title">불러오지 못했어요</p>
            <p className="status-hint">{message}</p>
            {onRetry && (
                <button type="button" className="btn-secondary status-retry" onClick={onRetry}>
                    다시 시도
                </button>
            )}
        </div>
    )
}
