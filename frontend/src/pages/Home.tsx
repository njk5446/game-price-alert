import { useEffect, useRef, useState } from 'react'
import type { FormEvent, KeyboardEvent } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { getDeals } from '../api/games'
import type { GameListItem } from '../api/games'
import { getErrorMessage } from '../api/client'
import { getMyWatchlist } from '../api/watchlist'
import type { Watchlist } from '../api/watchlist'
import { useAuth } from '../auth/AuthContext'
import GameCard from '../components/GameCard'
import { EmptyState, ErrorState, GameCardSkeletons, Loading } from '../components/Status'
import WatchModal from '../components/WatchModal'
import { DEFAULT_SORT, GENRES, SORTS } from '../genres'
import { discountTier, formatPrice } from '../format'

const AUTOCOMPLETE_COUNT = 8 // 자동완성에 보여 줄 게임 수

// 지금 화면에 쌓아 둔 목록: key가 현재 조건과 다르면 이전 조건의 목록이라 버림
interface ListState {
    key: string
    games: GameListItem[]
    nextOffset: number
    hasMore: boolean
}

export default function Home() {
    // 목록 조건(검색어, 장르, 정렬, 할인 중만 보기)은 주소에 둠: 뒤로 가기, 새로 고침, 주소 공유가 그대로 됨
    const [params, setParams] = useSearchParams()
    const keyword = params.get('q')                       // 엔터로 검색한 검색어 (없으면 둘러보기)
    const tag = params.get('tag')                          // 선택한 장르 (없으면 전체)
    const sort = params.get('sort') ?? DEFAULT_SORT        // 선택한 정렬 (주소에 없으면 인기 순)
    const saleParam = params.get('sale')
    const onSale = saleParam != null ? saleParam === '1' : keyword == null // 기본값: 둘러보기는 할인 중만, 검색은 모든 게임
    const queryKey = `${keyword ?? ''}|${tag ?? ''}|${sort}|${onSale}`

    const [list, setList] = useState<ListState>({ key: queryKey, games: [], nextOffset: 0, hasMore: true })
    const current = list.key === queryKey ? list : { key: queryKey, games: [], nextOffset: 0, hasMore: true }
    const [error, setError] = useState('')
    const [loading, setLoading] = useState(false) // 불러오는 중
    const activeKey = useRef(queryKey) // 응답이 돌아왔을 때 그 사이에 조건이 바뀌었는지 확인하는 데 씀
    useEffect(() => {
        activeKey.current = queryKey
    }, [queryKey])

    const [typed, setTyped] = useState<string | null>(null)         // 사용자가 직접 입력 중인 값 (null이면 주소의 검색어를 보여 줌)
    const inputValue = typed ?? keyword ?? ''
    // 자동완성 결과 (가격까지 담긴 목록 항목): 어떤 검색어의 결과인지(word)를 함께 두어, 지금 입력과 다르면 "찾는 중"으로 판단함
    const [suggestions, setSuggestions] = useState<{ word: string; games: GameListItem[] }>({ word: '', games: [] })
    const [suggestionsOpen, setSuggestionsOpen] = useState(false)   // 자동완성을 펼칠지 (바깥을 누르거나 Esc로 닫음, 검색어는 지우지 않음)
    const [searchError, setSearchError] = useState('')
    const bottomRef = useRef<HTMLDivElement>(null) // 목록 맨 아래 감지용
    const searchBoxRef = useRef<HTMLDivElement>(null) // 검색창 영역 (바깥 클릭 판단용)
    const { me } = useAuth()
    const [watched, setWatched] = useState<Map<string, Watchlist>>(new Map()) // 내가 찜한 게임 (itadId → 찜 정보): 하트를 채우고, 모달에서 목표가를 바꾸거나 삭제하기 위함
    const [watchTarget, setWatchTarget] = useState<GameListItem | null>(null) // 찜 모달에 띄울 게임

    // 로그인했을 때만 찜한 것으로 취급: 로그아웃하면 저장해 둔 목록이 남아 있어도 하트를 채우지 않음
    const isWatched = (itadId: string) => me != null && watched.has(itadId)

    // 로그인한 경우에만 내 찜 목록을 불러와서 이미 찜한 게임의 하트를 채움
    useEffect(() => {
        if (!me) return // 로그아웃 상태의 하트는 위 isWatched가 비워서 보여 줌
        let cancelled = false
        getMyWatchlist()
            .then((items) => {
                if (!cancelled) setWatched(new Map(items.map((item) => [item.itadId, item])))
            })
            .catch(() => {
                // 하트 표시만 못 채우는 것이라 오류 문구는 띄우지 않음 (찜하면 서버가 중복을 알려 줌)
            })
        return () => {
            cancelled = true
        }
    }, [me])

    // 주소의 조건 일부를 바꿈 (null이면 그 조건을 뺌). 새 주소로 이동하므로 뒤로 가기로 이전 조건으로 돌아갈 수 있음
    const updateParams = (patch: Record<string, string | null>) => {
        const next = new URLSearchParams(params)
        for (const [name, value] of Object.entries(patch)) {
            if (value == null || value === '') next.delete(name)
            else next.set(name, value)
        }
        setParams(next)
        setError('')
        setLoading(false)
    }

    // 다음 페이지 불러오기
    const loadMore = async () => {
        if (loading || error || !current.hasMore) return // 오류가 난 뒤에는 "다시 시도"를 누를 때까지 멈춤 (안 그러면 실패한 요청을 계속 되풀이함)
        const requested = queryKey
        setLoading(true)
        try {
            const data = await getDeals(current.nextOffset, 20, { tag, sort, keyword, onSale })
            if (requested !== activeKey.current) return // 기다리는 동안 조건이 바뀌었으면 이전 결과는 버림
            setList({
                key: requested,
                games: current.games.concat(data.games),
                nextOffset: data.nextOffset,
                hasMore: data.hasMore,
            })
        } catch (err) {
            if (requested === activeKey.current) setError(getErrorMessage(err))
        } finally {
            if (requested === activeKey.current) setLoading(false)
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

    // 입력이 멈춘 뒤 0.3초가 지나면 자동완성 (타이핑하는 동안은 요청하지 않음)
    useEffect(() => {
        const word = inputValue.trim()
        if (word.length < 2) return

        let cancelled = false
        const timer = setTimeout(async () => {
            try {
                // 목록 검색과 같은 API로 가격까지 한 번에 받음 (인기순으로 8개, 할인하지 않는 게임도 포함)
                const result = await getDeals(0, AUTOCOMPLETE_COUNT, { keyword: word, sort: 'popular', onSale: false })
                if (!cancelled) setSuggestions({ word, games: result.games })
            } catch {
                if (!cancelled) setSuggestions({ word, games: [] })
            }
        }, 300)

        return () => {
            cancelled = true     // 새로 입력하면 이전 결과는 버림
            clearTimeout(timer)
        }
    }, [inputValue])

    // 검색창 바깥을 누르면 자동완성만 닫음 (검색어는 그대로 둠)
    useEffect(() => {
        const onPointerDown = (e: PointerEvent) => {
            if (searchBoxRef.current && !searchBoxRef.current.contains(e.target as Node)) {
                setSuggestionsOpen(false)
            }
        }
        document.addEventListener('pointerdown', onPointerDown)
        return () => document.removeEventListener('pointerdown', onPointerDown)
    }, [])

    // 찾는 중: 2자 이상 입력했고 아직 그 검색어의 결과가 오지 않음 (입력 직후 0.3초 대기 시간도 포함)
    const typedWord = inputValue.trim()
    const suggesting = typedWord.length >= 2 && suggestions.word !== typedWord
    // 결과도 없고 찾는 중도 아니면(검색 결과 0건) 열지 않음. 이전 검색어의 결과가 남아 있으면 그대로 두고 흐리게 보여 줌
    const showSuggestions = suggestionsOpen && typedWord.length >= 2 && (suggesting || suggestions.games.length > 0)

    // 엔터나 검색 버튼: 제목에 걸린 모든 게임을 목록으로 보여 줌 (이미 고른 장르, 정렬, 할인 중만 보기는 그대로 두고 검색어만 바꿈)
    const submitSearch = (e: FormEvent) => {
        e.preventDefault()
        const word = inputValue.trim()
        if (word === '') {
            // 입력칸을 비우고 엔터를 치면 검색어만 빼고 둘러보기로 돌아감 (지우는 것만으로는 결과가 바뀌지 않음, 장르 등 다른 조건은 유지)
            setSearchError('')
            setSuggestionsOpen(false)
            setTyped(null)
            const next = new URLSearchParams(params)
            next.delete('q')
            setParams(next)
            return
        }
        if (word.length < 2) {
            setSearchError('검색어를 2자 이상 입력해 주세요.')
            return
        }
        setSearchError('')
        setSuggestionsOpen(false)
        setTyped(null)
        const next = new URLSearchParams(params)
        next.set('q', word)
        setParams(next)
    }

    const handleKeywordChange = (value: string) => {
        setTyped(value)
        setSuggestionsOpen(true)
        setSearchError('')
    }

    const handleSearchKeyDown = (e: KeyboardEvent) => {
        if (e.key === 'Escape') setSuggestionsOpen(false)
    }

    const empty = keyword != null
        ? (onSale
            ? { title: '할인 중인 게임이 없어요', hint: '“할인 중인 게임만”을 끄면 할인하지 않는 게임도 볼 수 있어요.' }
            : { title: `‘${keyword}’ 결과가 없어요`, hint: '영어 제목으로 검색하거나 철자를 확인해 보세요.' })
        : { title: '조건에 맞는 게임이 없어요', hint: '장르나 정렬 조건을 바꿔 보세요.' }

    return (
        <div className="page">
            <div className="search" ref={searchBoxRef} onKeyDown={handleSearchKeyDown}>
                <form onSubmit={submitSearch} role="search">
                    <div className="search-box">
                        <input
                            className="auth-input search-input"
                            type="search"
                            enterKeyHint="search"
                            placeholder="게임 검색 (영어, 2자 이상)"
                            aria-label="게임 검색"
                            value={inputValue}
                            onChange={(e) => handleKeywordChange(e.target.value)}
                            onFocus={() => setSuggestionsOpen(true)}
                        />
                        <button type="submit" className="search-button" aria-label="검색">
                            <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" aria-hidden="true">
                                <circle cx="11" cy="11" r="7" />
                                <path d="M20 20l-3.5-3.5" />
                            </svg>
                        </button>
                    </div>
                </form>
                {showSuggestions && (
                    <ul className={`suggestions${suggesting ? ' loading' : ''}`} aria-busy={suggesting}>
                        {suggesting && suggestions.games.length === 0 && Array.from({ length: 4 }, (_, i) => (
                            <li key={`sk${i}`} className="suggestion-skeleton" aria-hidden="true">
                                <span className="skeleton sk-thumb" />
                                <span className="skeleton skeleton-line sk-title" />
                                <span className="skeleton skeleton-line sk-price" />
                            </li>
                        ))}
                        {suggestions.games.map((game) => (
                            <li key={game.itadId}>
                                <Link to={`/games/${game.itadId}`}>
                                    {game.boxart ? <img src={game.boxart} alt="" /> : <span className="thumb-empty" />}
                                    <span className="sg-title">{game.title}</span>
                                    <span className="sg-price">
                                        {game.discountRate != null && game.discountRate > 0 && (
                                            <span className="badge" data-tier={discountTier(game.discountRate)}>-{game.discountRate}%</span>
                                        )}
                                        <span className="sg-prices">
                                            {game.currentPrice != null ? <strong>{formatPrice(game.currentPrice)}</strong> : <em>판매 정보 없음</em>}
                                            {game.discountRate != null && game.discountRate > 0 && game.regularPrice != null && <s>{formatPrice(game.regularPrice)}</s>}
                                        </span>
                                    </span>
                                </Link>
                            </li>
                        ))}
                    </ul>
                )}
            </div>
            {searchError && <p className="auth-hint error list-status">{searchError}</p>}

            {/* 장르 칩: 하나만 선택. 검색 중에도 함께 쓸 수 있음 */}
            <div className="chips" role="group" aria-label="장르">
                {GENRES.map((genre) => (
                    <button
                        key={genre.label}
                        type="button"
                        className={`chip${genre.tag === tag ? ' active' : ''}`}
                        aria-pressed={genre.tag === tag}
                        onClick={() => updateParams({ tag: genre.tag })}
                    >
                        {genre.label}
                    </button>
                ))}
            </div>

            {/* 왼쪽: 할인 중인 게임만 보기 스위치, 오른쪽: 정렬 */}
            <div className="list-head">
                <label className="switch">
                    <input
                        type="checkbox"
                        role="switch"
                        checked={onSale}
                        onChange={(e) => updateParams({ sale: e.target.checked ? '1' : '0' })}
                    />
                    <span className="switch-track" aria-hidden="true" />
                    <span>할인 중인 게임만</span>
                </label>
                <select
                    className="sort-select"
                    aria-label="정렬"
                    value={sort}
                    onChange={(e) => updateParams({ sort: e.target.value === DEFAULT_SORT ? null : e.target.value })} // 기본값이면 주소에서 뺌
                >
                    {SORTS.map((option) => (
                        <option key={option.value} value={option.value}>{option.label}</option>
                    ))}
                </select>
            </div>

            {current.games.length === 0 && loading && <GameCardSkeletons />}
            {current.games.length > 0 && (
                <ul className="game-grid">
                    {current.games.map((game) => (
                        <GameCard key={game.itadId} game={game} watched={isWatched(game.itadId)} onHeart={setWatchTarget} />
                    ))}
                </ul>
            )}
            <div ref={bottomRef} style={{ height: 1 }} />
            {current.games.length > 0 && loading && <Loading />}
            {error && <ErrorState message={error} onRetry={() => setError('')} />}
            {!current.hasMore && !loading && !error && (
                current.games.length === 0
                    ? <EmptyState title={empty.title} hint={empty.hint} />
                    : <p className="list-end"><span>모든 게임을 확인했어요</span></p>
            )}

            {watchTarget && (
                <WatchModal
                    game={watchTarget}
                    loggedIn={me != null}
                    existing={me != null ? watched.get(watchTarget.itadId) : undefined}
                    onChange={(itadId, item) =>
                        setWatched((prev) => {
                            const next = new Map(prev)
                            if (item) next.set(itadId, item)
                            else next.delete(itadId) // 찜 삭제
                            return next
                        })
                    }
                    onClose={() => setWatchTarget(null)}
                />
            )}
        </div>
    )
}
