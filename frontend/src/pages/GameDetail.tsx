import { useEffect, useState } from 'react'
import { useParams } from 'react-router-dom'
import { getGameDetail } from '../api/games'
import type { GameDetail as GameDetailType } from '../api/games'
import { getErrorMessage } from '../api/client'
import { useAuth } from '../auth/AuthContext'
import { getMyWatchlist } from '../api/watchlist'
import type { Watchlist } from '../api/watchlist'
import PriceChart from '../components/PriceChart'
import WatchModal from '../components/WatchModal'
import { ErrorState, Loading } from '../components/Status'
import { discountTier, flagLabel, formatDate, formatPrice } from '../format'

// 이력을 처음에 몇 줄까지 보여 줄지
const HISTORY_PREVIEW = 8

export default function GameDetail() {
    const { itadId } = useParams() // 주소의 /games/:itadId 부분
    const { me } = useAuth()
    const [game, setGame] = useState<GameDetailType | null>(null)
    const [error, setError] = useState('')
    const [watch, setWatch] = useState<Watchlist | null>(null) // 이 게임을 이미 찜했다면 그 찜 정보
    const [modalOpen, setModalOpen] = useState(false)
    const [showAll, setShowAll] = useState(false)

    useEffect(() => {
        if (!itadId) return
        const load = async () => {
            try {
                setGame(await getGameDetail(itadId))
            } catch (err) {
                setError(getErrorMessage(err))
            }
        }
        load()
    }, [itadId])

    // 로그인했으면 이 게임을 이미 찜했는지 확인해서 버튼 모양에 반영
    useEffect(() => {
        if (!me || !itadId) return
        let cancelled = false
        getMyWatchlist()
            .then((items) => {
                if (!cancelled) setWatch(items.find((item) => item.itadId === itadId) ?? null)
            })
            .catch(() => {
                // 버튼 표시만 못 맞추는 것이라 오류 문구는 띄우지 않음
            })
        return () => {
            cancelled = true
        }
    }, [me, itadId])

    if (error) return <ErrorState message={error} />
    if (!game) return <Loading />

    const watched = me != null && watch != null
    const rate = game.discountRate ?? 0
    const flag = flagLabel(game.flag)
    const low = game.historyLow

    // 정가: 최신 이력에서 가져옴 (상세 응답에 따로 없음)
    const latest = [...game.priceHistory].sort((a, b) => new Date(b.changedAt).getTime() - new Date(a.changedAt).getTime())
    const regular = latest.find((item) => item.regularPrice != null)?.regularPrice ?? null

    // 현재가가 해당 기간 최저가와 같거나 낮으면 강조
    const isLow = (value: number | null | undefined) => game.currentPrice != null && value != null && game.currentPrice <= value

    const lows = [
        { label: '전체 기간', value: low?.all },
        { label: '1년', value: low?.year1 },
        { label: '3개월', value: low?.month3 },
    ]

    const rows = showAll ? latest : latest.slice(0, HISTORY_PREVIEW)

    return (
        <div className="page detail">
            <section className="detail-hero">
                <div className="detail-cover">
                    {game.boxart ? <img src={game.boxart} alt="" /> : <div className="thumb-empty" />}
                </div>
                <div className="detail-info">
                    <h1 className="detail-title">{game.title}</h1>
                    <div className="detail-tags">
                        {rate > 0 && <span className="badge" data-tier={discountTier(rate)}>-{rate}%</span>}
                        {game.flag && flag && <span className="flag-chip" data-flag={game.flag}>{flag}</span>}
                    </div>
                    <div className="detail-price">
                        {game.currentPrice != null ? (
                            <>
                                <strong>{formatPrice(game.currentPrice)}</strong>
                                {rate > 0 && regular != null && <s>{formatPrice(regular)}</s>}
                            </>
                        ) : (
                            <span className="price-none">스팀 판매 정보 없음</span>
                        )}
                    </div>
                    {game.saleEndsAt && <p className="detail-sub">할인 종료 {formatDate(game.saleEndsAt)}</p>}
                    <button
                        type="button"
                        className={`detail-watch${watched ? ' on' : ''}`}
                        onClick={() => setModalOpen(true)}
                    >
                        <svg width="18" height="18" viewBox="0 0 24 24" fill={watched ? 'currentColor' : 'none'} stroke="currentColor" strokeWidth="2" strokeLinejoin="round" aria-hidden="true">
                            <path d="M12 21s-7-4.6-9.3-9A5.4 5.4 0 0 1 12 6.6 5.4 5.4 0 0 1 21.3 12C19 16.4 12 21 12 21z" />
                        </svg>
                        {watched ? '찜한 게임 (목표가 변경)' : '찜하고 가격 알림 받기'}
                    </button>
                </div>
            </section>

            <section className="detail-section">
                <h2>역대 최저가</h2>
                <div className="low-grid">
                    {lows.map((item) => (
                        <div key={item.label} className={`low-card${isLow(item.value) ? ' now' : ''}`}>
                            <span className="low-label">{item.label}</span>
                            <strong>{item.value != null ? formatPrice(item.value) : '-'}</strong>
                            {isLow(item.value) && <span className="low-now">지금이 최저가</span>}
                        </div>
                    ))}
                </div>
            </section>

            <section className="detail-section">
                <h2>가격 변동</h2>
                <PriceChart history={game.priceHistory} />
            </section>

            {latest.length > 0 && (
                <section className="detail-section">
                    <h2>가격 이력</h2>
                    <table className="history-table">
                        <thead>
                            <tr>
                                <th>날짜</th>
                                <th>판매가</th>
                                <th>정가</th>
                                <th>할인</th>
                            </tr>
                        </thead>
                        <tbody>
                            {rows.map((item) => (
                                <tr key={item.changedAt}>
                                    <td>{formatDate(item.changedAt)}</td>
                                    <td className="num strong">{item.price != null ? formatPrice(item.price) : '-'}</td>
                                    <td className="num">{item.regularPrice != null ? formatPrice(item.regularPrice) : '-'}</td>
                                    <td className="num">{item.discountRate ? `-${item.discountRate}%` : '-'}</td>
                                </tr>
                            ))}
                        </tbody>
                    </table>
                    {latest.length > HISTORY_PREVIEW && (
                        <button type="button" className="btn-secondary history-more" onClick={() => setShowAll((v) => !v)}>
                            {showAll ? '접기' : `전체 ${latest.length}건 보기`}
                        </button>
                    )}
                </section>
            )}

            {modalOpen && (
                <WatchModal
                    game={game}
                    loggedIn={me != null}
                    existing={watch ?? undefined}
                    onChange={(_, item) => setWatch(item)}
                    onClose={() => setModalOpen(false)}
                />
            )}
        </div>
    )
}
