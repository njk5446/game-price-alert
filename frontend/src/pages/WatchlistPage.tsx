import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { getMyWatchlist } from '../api/watchlist'
import type { Watchlist } from '../api/watchlist'
import { getErrorMessage } from '../api/client'
import { formatDate, formatPrice } from '../format'
import { hasReachedTarget } from '../watchStatus'
import WatchModal from '../components/WatchModal'
import { EmptyState, ErrorState, Loading } from '../components/Status'

export default function WatchlistPage() {
    const [items, setItems] = useState<Watchlist[]>([])
    const [error, setError] = useState('')       // 목록 불러오기 오류
    const [loading, setLoading] = useState(true) // 처음 불러오는 중
    const [editing, setEditing] = useState<{ item: Watchlist; deleting: boolean } | null>(null) // 모달에 띄울 찜 (deleting이면 삭제 확인부터 시작)

    useEffect(() => {
        const load = async () => {
            try {
                setItems(await getMyWatchlist())
            } catch (err) {
                setError(getErrorMessage(err))
            } finally {
                setLoading(false)
            }
        }
        load()
    }, [])

    if (error) return <ErrorState message={error} />
    if (loading) return <Loading overlay />

    // 목표가에 도달한 게임을 위로 올려서, 지금 살 만한 게임이 먼저 보이게 함
    const sorted = [...items].sort((a, b) => Number(hasReachedTarget(b)) - Number(hasReachedTarget(a)))
    const reached = items.filter(hasReachedTarget).length

    return (
        <div className="page watch-page">
            <div className="list-head">
                <h1>내 찜 목록</h1>
                {items.length > 0 && (
                    <span className="watch-count">
                        {items.length}개{reached > 0 && <> · <em>{reached}개 목표가 도달</em></>}
                    </span>
                )}
            </div>

            {items.length === 0 ? (
                <EmptyState
                    title="아직 찜한 게임이 없어요"
                    hint="마음에 드는 게임의 하트를 누르고 목표가를 정해 두면, 그 가격 이하로 내려갈 때 메일로 알려 드려요."
                    action={<Link to="/" className="btn-primary empty-link">할인 중인 게임 보러 가기</Link>}
                />
            ) : (
                <ul className="watch-list">
                    {sorted.map((item) => {
                        const reachedTarget = hasReachedTarget(item)
                        const gap = item.currentPrice != null ? item.currentPrice - item.targetPrice : null
                        return (
                            <li key={item.watchlistId} className={`watch-row${reachedTarget ? ' reached' : ''}`}>
                                <Link to={`/games/${item.itadId}`} className="watch-thumb">
                                    {item.boxart ? <img src={item.boxart} alt="" loading="lazy" /> : <span className="thumb-empty" />}
                                </Link>
                                <div className="watch-main">
                                    <Link to={`/games/${item.itadId}`} className="watch-name">{item.title}</Link>
                                    <div className="watch-prices">
                                        <span>현재가 <strong>{item.currentPrice != null ? formatPrice(item.currentPrice) : '확인 전'}</strong></span>
                                        <span>목표가 <strong>{formatPrice(item.targetPrice)}</strong></span>
                                    </div>
                                    <p className="watch-status">
                                        {reachedTarget
                                            ? '목표가에 도달했어요'
                                            : gap != null
                                                ? `목표가까지 ${formatPrice(gap)} 남았어요`
                                                : '가격을 확인하는 중이에요'}
                                        {item.lastCheckedAt && <span className="watch-checked"> · {formatDate(item.lastCheckedAt)} 확인</span>}
                                    </p>
                                </div>
                                <div className="watch-actions">
                                    {/* 바로 사러 갈 수 있게 스토어 링크를 둠 (ITAD 주소 그대로 새 탭, 아직 가격을 확인하기 전이라 링크가 없으면 숨김) */}
                                    {item.dealUrl && (
                                        <a className="watch-store" href={item.dealUrl} target="_blank" rel="noopener noreferrer">
                                            스토어에서 보기
                                            <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
                                                <path d="M14 4h6v6M20 4l-9 9M18 14v5a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1h5" />
                                            </svg>
                                        </a>
                                    )}
                                    <button type="button" className="btn-primary watch-edit" onClick={() => setEditing({ item, deleting: false })}>
                                        목표가 수정
                                    </button>
                                    <button
                                        type="button"
                                        className="watch-remove"
                                        aria-label={`${item.title} 찜 삭제`}
                                        title="찜 삭제"
                                        onClick={() => setEditing({ item, deleting: true })}
                                    >
                                        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
                                            <path d="M4 7h16M10 11v6M14 11v6M6 7l1 12a2 2 0 0 0 2 2h6a2 2 0 0 0 2-2l1-12M9 7V4h6v3" />
                                        </svg>
                                    </button>
                                </div>
                            </li>
                        )
                    })}
                </ul>
            )}

            {editing && (
                <WatchModal
                    game={editing.item}
                    loggedIn
                    existing={editing.item}
                    startWithDelete={editing.deleting}
                    onChange={(_, item) =>
                        setItems((prev) =>
                            item
                                ? prev.map((p) => (p.watchlistId === item.watchlistId ? item : p))
                                : prev.filter((p) => p.watchlistId !== editing.item.watchlistId), // 삭제
                        )
                    }
                    onClose={() => setEditing(null)}
                />
            )}
        </div>
    )
}
