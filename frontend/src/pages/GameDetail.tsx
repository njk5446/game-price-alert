import { useEffect, useState } from 'react'
import type { CSSProperties } from 'react'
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
import { discountTier, flagLabel, formatDate, formatPrice, saleEndInfo } from '../format'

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
    const [now] = useState(() => Date.now()) // 남은 기간 계산의 기준 시각: 렌더마다 바뀌지 않게 처음 한 번만 정함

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
    if (!game) return <Loading overlay />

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

    // 구매 판단 한 줄: 지금 가격이 역대 최저가와 얼마나 차이 나는지
    const cur = game.currentPrice
    const lowest = low?.all ?? null
    let verdict: { text: string; best: boolean } | null = null
    if (cur != null && lowest != null) {
        verdict = cur <= lowest
            ? { text: '지금이 역대 최저가예요', best: true }
            : { text: `역대 최저가보다 ${formatPrice(cur - lowest)} 비싸요`, best: false }
    }

    // 이력 요약: 할인한 기록만 모아 횟수, 평균 할인율, 마지막 할인 날짜
    const sales = latest.filter((item) => (item.discountRate ?? 0) > 0)
    const avgCut = sales.length > 0 ? Math.round(sales.reduce((sum, item) => sum + (item.discountRate ?? 0), 0) / sales.length) : 0

    return (
        <div className="page detail">
            <section
                className={`detail-hero${game.banner ? ' has-bg' : ''}`}
                style={game.banner ? ({ '--hero-bg': `url("${game.banner}")` } as CSSProperties) : undefined}
            >
                {/* 가로 이미지가 있으면 가로로, 없으면 세로 표지로 보여 줌 (둘 다 없으면 서비스 이름 자리 표시) */}
                <div className={`detail-cover${game.banner ? ' wide' : ''}`}>
                    {game.banner || game.boxart ? <img src={game.banner ?? game.boxart ?? ''} alt="" /> : <div className="thumb-empty" />}
                </div>
                <div className="detail-info">
                    <h1 className="detail-title">{game.title}</h1>
                    <div className="detail-tags">
                        {rate > 0 && <span className="badge" data-tier={discountTier(rate)}>-{rate}%</span>}
                        {game.flag && flag && <span className="flag-chip" data-flag={game.flag}>{flag}</span>}
                    </div>
                    {verdict && <p className={`detail-verdict${verdict.best ? ' best' : ''}`}>{verdict.text}</p>}
                    {/* 가격과 찜 버튼을 한 묶음으로: 이 가격을 보고 바로 누르는 버튼으로 읽히게 함 */}
                    <div className="detail-buy">
                        <div>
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
                            {game.saleEndsAt && <SaleEnd endsAt={game.saleEndsAt} now={now} />}
                        </div>
                        <button
                            type="button"
                            className={`detail-watch${watched ? ' on' : ''}`}
                            onClick={() => setModalOpen(true)}
                        >
                            <svg width="18" height="18" viewBox="0 0 24 24" fill={watched ? 'currentColor' : 'none'} stroke="currentColor" strokeWidth="2" strokeLinejoin="round" aria-hidden="true">
                                <path d="M12 21s-7-4.6-9.3-9A5.4 5.4 0 0 1 12 6.6 5.4 5.4 0 0 1 21.3 12C19 16.4 12 21 12 21z" />
                            </svg>
                            {watched ? '찜한 게임 (목표가 수정)' : '찜하고 가격 알림 받기'}
                        </button>
                    </div>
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

            {/* 그래프와 이력 표를 나란히: 넓은 화면에서는 두 칸, 좁으면 위아래로 쌓임 */}
            <div className="detail-split">
                <section className="detail-section">
                    <h2>가격 변동</h2>
                    <PriceChart history={game.priceHistory} targetPrice={me != null && watch != null ? watch.targetPrice : null} />
                </section>

                {latest.length > 0 && (
                    <section className="detail-section">
                        <h2>가격 이력</h2>
                        {sales.length > 0 && (
                            <p className="history-summary">
                                할인 <strong>{sales.length}회</strong> · 평균 할인율 <strong>-{avgCut}%</strong> · 마지막 할인 <strong>{formatDate(sales[0].changedAt)}</strong>
                            </p>
                        )}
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
            </div>

            {modalOpen && (
                <WatchModal
                    game={game}
                    lowestPrice={lowest}
                    loggedIn={me != null}
                    existing={watch ?? undefined}
                    onChange={(_, item) => setWatch(item)}
                    onClose={() => setModalOpen(false)}
                />
            )}
        </div>
    )
}

// 할인 종료 안내: 구매 결정에 중요해서 가격 바로 아래에 눈에 띄는 알약 모양으로 보여 줌 (3일 이하면 붉은 계열로 강조)
function SaleEnd({ endsAt, now }: { endsAt: string; now: number }) {
    const info = saleEndInfo(endsAt, now)
    if (!info.label) return null
    return (
        <p className={`sale-end${info.urgent ? ' urgent' : ''}${info.expired ? ' expired' : ''}`}>
            <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" aria-hidden="true">
                <circle cx="12" cy="13" r="8" />
                <path d="M12 9v4l2.5 2M9 2h6" />
            </svg>
            <strong>{info.label}</strong>
            {!info.expired && <span>{formatDate(endsAt)}까지</span>}
        </p>
    )
}
