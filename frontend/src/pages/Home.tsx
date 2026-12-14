import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { getDeals, searchGames } from '../api/games'
import type { GameListItem, GameSearchResult } from '../api/games'
import { getErrorMessage } from '../api/client'
import { flagLabel, formatPrice } from '../format'

export default function Home() {
    const [games, setGames] = useState<GameListItem[]>([])
    const [error, setError] = useState('')
    const [keyword, setKeyword] = useState('')                      // 검색창 입력값
    const [suggestions, setSuggestions] = useState<GameSearchResult[]>([]) // 미리보기 결과
    const [nextOffset, setNextOffset] = useState(0) // 다음에 요청할 위치
    const [hasMore, setHasMore] = useState(true) // 더 있는지
    const [loading, setLoading] = useState(false) // 불러오는 중
    const bottomRef = useRef<HTMLDivElement>(null) // 목록 맨 아래 감지용

    // 다음 페이지 불러오기
    const loadMore = async () => {
        if (loading || !hasMore) return
        setLoading(true)
        try {
            const data = await getDeals(nextOffset)
            setGames(games.concat(data.games))
            setNextOffset(data.nextOffset)
            setHasMore(data.hasMore)
        } catch (err) {
            setError(getErrorMessage(err))
        } finally {
            setLoading(false)
        }
    }

    // 맨 아래 요소가 화면에 보이면 다음 페이지 요청
    useEffect(() => {
        const target = bottomRef.current
        if (!target) return

        const observer = new IntersectionObserver((entries) => {
            if (entries[0].isIntersecting) loadMore()
        }, { rootMargin: '300px' }) // 바닥 300px 전에 미리 불러옴
        observer.observe(target)

        return () => observer.disconnect()
    })

    // 입력이 멈춘 뒤 0.3초가 지나면 검색 (타이핑하는 동안은 요청하지 않음)
    useEffect(() => {
        const word = keyword.trim()
        if (word.length < 2) return

        let cancelled = false
        const timer = setTimeout(async () => {
            try {
                const result = await searchGames(word)
                if (!cancelled) setSuggestions(result)
            } catch {
                if (!cancelled) setSuggestions([])
            }
        }, 300)

        return () => {
            cancelled = true     // 새로 입력하면 이전 검색 결과는 버림
            clearTimeout(timer)
        }
    }, [keyword])

    if (error) return <p style={{ color: 'red' }}>{error}</p>

    const showSuggestions = keyword.trim().length >= 2 && suggestions.length > 0

    return (
        <div className="page">
            <div className="search">
                <input
                    className="auth-input"
                    type="search"
                    placeholder="게임 검색 (영어, 2자 이상)"
                    value={keyword}
                    onChange={(e) => setKeyword(e.target.value)}
                />
                {showSuggestions && (
                    <ul className="suggestions">
                        {suggestions.map((game) => (
                            <li key={game.itadId}>
                                <Link to={`/games/${game.itadId}`}>
                                    {game.boxart ? <img src={game.boxart} alt="" /> : <span className="thumb-empty" />}
                                    <span>{game.title}</span>
                                </Link>
                            </li>
                        ))}
                    </ul>
                )}
            </div>

            <h1>할인 중인 게임</h1>
            <ul className="game-grid">
                {games.map((game) => (
                    <li key={game.itadId}>
                        {/* 카드 전체가 링크: 제목만이 아니라 어디를 눌러도 상세로 이동 (모바일에서 누르기 쉽게) */}
                        <Link className="game-card" to={`/games/${game.itadId}`}>
                            {/* 표지 위에 할인율과 최저가 배지를 겹쳐 올려서 가장 먼저 눈에 들어오게 함 */}
                            <div className="game-card-cover">
                                {game.boxart ? <img src={game.boxart} alt="" loading="lazy" /> : <span className="thumb-empty" />}
                                {game.discountRate != null && game.discountRate > 0 && (
                                    <span className="badge cover-badge-top">-{game.discountRate}%</span>
                                )}
                                {flagLabel(game.flag) && <span className="flag-badge">{flagLabel(game.flag)}</span>}
                            </div>
                            <div className="game-card-info">
                                <span className="game-card-title">{game.title}</span>
                                <div className="game-card-price">
                                    {/* 정가에 줄을 그어 할인된 현재가와 한눈에 비교되게 함 */}
                                    {game.regularPrice != null && game.regularPrice !== game.currentPrice && (
                                        <s className="price-regular">{formatPrice(game.regularPrice)}</s>
                                    )}
                                    <strong>{formatPrice(game.currentPrice)}</strong>
                                </div>
                            </div>
                        </Link>
                    </li>
                ))}
            </ul>
            <div ref={bottomRef} style={{ height: 1 }} />
            {loading && <p className="list-status">불러오는 중...</p>}
            {!hasMore && <p className="list-status">마지막입니다.</p>}
        </div>
    )
}