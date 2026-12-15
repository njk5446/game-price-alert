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
import { discountTier, durationDays, flagLabel, formatDate, formatFullDate, formatPrice, formatRange, saleEndInfo } from '../format'

// 이력을 처음에 몇 줄까지 보여 줄지
const HISTORY_PREVIEW = 5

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

    // 최저가 기록: 스팀 가격 이력에서 직접 계산함
    // ITAD가 주는 역대 최저가(historyLow)는 환율 환산 등으로 스팀 이력에 없는 값일 수 있어서(예: 스팀 최저가 8,250원인데 8,066원), 그대로 쓰면 "지금이 이미 스팀 최저가"인데도 "더 비싸요"로 보이고 날짜도 찾을 수 없음
    // 이력이 비어 있을 때만 ITAD 값으로 대신함. 값이 같은 기록이 여러 번이면 가장 최근 시점을 날짜로 씀 (그래프의 금색 점과 같은 기준)
    const priced = latest.filter((item) => item.price != null) // 최신순
    const lowestOf = (items: typeof priced) => {
        if (items.length === 0) return null
        const min = Math.min(...items.map((item) => item.price as number))
        return { value: min, date: items.find((item) => item.price === min)?.changedAt ?? null }
    }
    // 기간 안의 최저가: 기간 안의 기록과, 기간 시작 전부터 그때까지 이어진 직전 가격을 함께 봄
    const lowestSince = (days: number) => {
        const start = now - days * 86_400_000
        const inRange = priced.filter((item) => new Date(item.changedAt).getTime() >= start)
        const before = priced.find((item) => new Date(item.changedAt).getTime() < start)
        return lowestOf(before ? [...inRange, before] : inRange)
    }
    const lowAll = lowestOf(priced) ?? (low?.all != null ? { value: low.all, date: null } : null)
    const lowYear = lowestSince(365) ?? (low?.year1 != null ? { value: low.year1, date: null } : null)
    const lowMonths3 = lowestSince(90) ?? (low?.month3 != null ? { value: low.month3, date: null } : null)

    const lows: { label: string; value: number; date: string | null }[] = []
    if (lowAll) lows.push({ label: '역대 최저가', ...lowAll })
    // 세 기간을 항상 같은 모양으로 보여 줌 (값이 같아도 숨기지 않음: 있을 때와 없을 때의 모양이 달라 헷갈리는 것을 피함)
    if (lowYear) lows.push({ label: '최근 1년 최저가', ...lowYear })
    if (lowMonths3) lows.push({ label: '최근 3개월 최저가', ...lowMonths3 })

    // 할인 한 번을 한 줄로: 이력은 가격이 바뀔 때마다 한 건이라 "할인 시작"과 "원래 가격으로 복귀"가 따로 있음
    // 할인 기록만 남기고, 바로 다음(더 최근) 기록의 시점을 그 할인이 끝난 때로 봄 (없으면 아직 진행 중)
    const saleRows = latest.flatMap((item, i) => ((item.discountRate ?? 0) > 0 ? [{ item, end: i > 0 ? latest[i - 1].changedAt : null }] : []))

    const rows = showAll ? saleRows : saleRows.slice(0, HISTORY_PREVIEW)

    // 구매 판단 한 줄: 지금 가격이 역대 최저가와 얼마나 차이 나는지
    const cur = game.currentPrice
    const lowest = lowAll?.value ?? null
    // 역대 최저가와 같은 가격이 여러 번 있으면 가장 최근 한 곳에만 강조 (전부 칠하면 강조의 의미가 없어지고, 차트의 금색 점과도 같은 기준)
    const lowestAt = lowest == null ? null : (saleRows.find(({ item }) => item.price === lowest)?.item.changedAt ?? null)
    let verdict: { text: string; best: boolean } | null = null
    if (cur != null && lowest != null) {
        verdict = cur <= lowest
            ? { text: '지금이 역대 최저가예요', best: true }
            : { text: `역대 최저가보다 ${formatPrice(cur - lowest)} 비싸요`, best: false }
    }

    // 이력 요약: 할인한 기록만 모아 횟수, 평균 할인율, 최근 할인 날짜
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
                        <div className="detail-actions">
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
                        {game.storeUrl && (
                            // 구매 링크는 ITAD가 준 주소 그대로 새 탭으로 엶 (주소를 바꾸면 추적 링크가 깨질 수 있음)
                            <a className="detail-store" href={game.storeUrl} target="_blank" rel="noopener noreferrer">
                                스토어에서 보기
                                <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
                                    <path d="M14 4h6v6M20 4l-9 9M18 14v5a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1h5" />
                                </svg>
                            </a>
                        )}
                        </div>
                    </div>
                </div>
            </section>

            {lows.length > 0 && (
                <section className="detail-section">
                    <h2>최저가 기록</h2>
                    <div className="low-grid">
                        {lows.map((item) => (
                            <div key={item.label} className="low-card">
                                <div className="low-main">
                                    <span className="low-label">{item.label}</span>
                                    <strong>{formatPrice(item.value)}</strong>
                                </div>
                                {item.date && <span className="low-date">({formatDate(item.date)})</span>}
                            </div>
                        ))}
                    </div>
                </section>
            )}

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
                                {regular != null && <span>정가 <strong>{formatPrice(regular)}</strong></span>}
                                <span>할인 <strong>{sales.length}회</strong></span>
                                <span>평균 할인율 <strong>-{avgCut}%</strong></span>
                                <span>최근 할인 <strong>{formatDate(sales[0].changedAt)}</strong></span>
                            </p>
                        )}
                        {saleRows.length === 0 ? (
                            <p className="history-summary">아직 할인 기록이 없어요</p>
                        ) : (
                            <table className="history-table">
                                <thead>
                                    <tr>
                                        <th>할인 기간</th>
                                        <th>판매가</th>
                                        <th>할인</th>
                                        <th>기간</th>
                                    </tr>
                                </thead>
                                <tbody>
                                    {rows.map(({ item, end }) => (
                                        <tr key={item.changedAt} className={item.changedAt === lowestAt ? 'lowest' : undefined}>
                                            <td>{formatRange(item.changedAt, end)}</td>
                                            <td className="num strong">
                                                {item.changedAt === lowestAt && <span className="history-badge">역대 최저가</span>}
                                                {item.price != null ? formatPrice(item.price) : '-'}
                                            </td>
                                            <td className="num">-{item.discountRate}%</td>
                                            <td className="num">{durationDays(item.changedAt, end, now)}일{end === null ? '째' : ''}</td>
                                        </tr>
                                    ))}
                                </tbody>
                            </table>
                        )}
                        {saleRows.length > HISTORY_PREVIEW && (
                            <button type="button" className={`history-more${showAll ? ' open' : ''}`} onClick={() => setShowAll((v) => !v)} aria-expanded={showAll}>
                                {showAll ? '접기' : `할인 ${saleRows.length}건 모두 보기`}
                                <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.5" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
                                    <path d="M6 9l6 6 6-6" />
                                </svg>
                            </button>
                        )}
                    </section>
                )}
            </div>

            {modalOpen && (
                <WatchModal
                    game={{ ...game, regularPrice: regular }}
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
            {!info.expired && <span>{formatFullDate(endsAt)}까지</span>}
        </p>
    )
}
