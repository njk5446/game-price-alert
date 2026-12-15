import { useEffect, useRef, useState } from 'react'
import type { SyntheticEvent } from 'react'
import { Link } from 'react-router-dom'
import { addWatch, removeWatch, updateTargetPrice } from '../api/watchlist'
import type { Watchlist } from '../api/watchlist'
import { getErrorMessage } from '../api/client'
import { formatPrice } from '../format'
import Modal from './Modal'

// 처리 중인 버튼 안에 넣는 작은 돌아가는 원
const BusySpinner = () => <span className="spinner btn-spinner" aria-hidden="true" />

// 찜 모달에 보여 줄 게임 정보 (목록 카드의 일부)
export interface WatchTarget {
    itadId: string
    title: string
    boxart: string | null
    currentPrice: number | null
    regularPrice?: number | null // 정가(할인 전 가격): 있으면 정가를 100%로 하는 슬라이더를 보여 줌
}

interface Props {
    game: WatchTarget
    loggedIn: boolean // 로그인 안 했으면 찜 대신 로그인 안내를 보여 줌
    existing?: Watchlist // 이미 찜한 게임이면 그 찜 정보: 새로 찜하는 대신 목표가 수정과 찜 삭제를 보여 줌
    onChange: (itadId: string, item: Watchlist | null) => void // 찜 추가/수정(item) 또는 삭제(null)를 목록에 알림 (하트 표시 갱신용)
    onClose: () => void
    startWithDelete?: boolean // true면 삭제 확인 화면으로 바로 시작 (목록의 X 버튼에서 열 때)
}

const MAX_PRICE = 10_000_000 // 터무니없이 큰 값 방지
const PRICE_UNIT = 10 // 슬라이더로 만든 금액은 10원 단위로 내림 (예: 3,157원 → 3,150원)

// 찜 모달: 하나의 창에서 찜하기, 목표가 수정, 찜 삭제를 모두 처리함
// 목표가는 새로 찜할 때는 현재가, 이미 찜했을 때는 기존 목표가를 기본값으로 채워서 입력을 줄임
export default function WatchModal({ game, loggedIn, existing, onChange, onClose, startWithDelete = false }: Props) {
    const [price, setPrice] = useState(() => {
        if (existing) return String(existing.targetPrice)
        return game.currentPrice != null ? String(game.currentPrice) : ''
    })
    const [error, setError] = useState('')
    const [submitting, setSubmitting] = useState(false)
    const [confirmingDelete, setConfirmingDelete] = useState(startWithDelete) // 삭제는 되돌리기 어려워서 한 번 더 물어봄
    const [done, setDone] = useState<{ title: string; desc: string } | null>(null) // 처리가 끝나면 결과 화면을 보여 줌
    const inputRef = useRef<HTMLInputElement>(null)

    useEffect(() => {
        inputRef.current?.focus()
        inputRef.current?.select() // 기본값을 바로 덮어쓸 수 있게 선택해 둠
    }, [])

    const amount = Number(price)
    const valid = price !== '' && Number.isInteger(amount) && amount > 0 && amount <= MAX_PRICE
    // 슬라이더용: 정가를 100%로 보고 입력값과 현재가가 각각 몇 % 위치인지 계산 (올리든 내리든 정가 안에서 자유롭게 정함)
    const regularPrice = game.regularPrice != null && game.regularPrice > 0 ? game.regularPrice : null
    const percentOfRegular = (value: number) => Math.round((value / (regularPrice as number)) * 100)
    const sliderPercent = valid && regularPrice != null ? Math.min(100, percentOfRegular(amount)) : regularPrice != null && game.currentPrice != null ? Math.min(100, percentOfRegular(game.currentPrice)) : 0
    const sliderLabel =
        regularPrice == null
            ? ''
            : valid && amount > regularPrice
              ? `정가(${formatPrice(regularPrice)})보다 높은 금액이에요`
              : `정가(${formatPrice(regularPrice)})의 ${valid ? percentOfRegular(amount) : sliderPercent}%${game.currentPrice != null ? ` · 현재가는 ${percentOfRegular(game.currentPrice)}%` : ''}`
    const changed = !existing || amount !== existing.targetPrice // 기존 목표가와 같으면 수정 버튼을 막음

    // 서버 호출 공통 처리: 중복 클릭 방지, 실패하면 서버가 준 이유를 창 안에 보여 줌
    const run = async (action: () => Promise<void>) => {
        if (submitting) return
        setError('')
        setSubmitting(true)
        try {
            await action()
        } catch (err) {
            setError(getErrorMessage(err))
        } finally {
            setSubmitting(false)
        }
    }

    const handleSubmit = (e: SyntheticEvent) => {
        e.preventDefault()
        if (!valid || !changed) return
        run(async () => {
            if (existing) {
                await updateTargetPrice(existing.watchlistId, amount)
                onChange(game.itadId, { ...existing, targetPrice: amount })
                setDone({ title: '목표가를 수정했어요', desc: `${formatPrice(amount)} 이하가 되면 메일로 알려 드릴게요.` })
            } else {
                const added = await addWatch(game.itadId, amount)
                onChange(game.itadId, added)
                setDone({ title: '찜했어요', desc: `${formatPrice(amount)} 이하가 되면 메일로 알려 드릴게요.` })
            }
        })
    }

    const handleRemove = () => {
        if (!existing) return
        run(async () => {
            await removeWatch(existing.watchlistId)
            onChange(game.itadId, null)
            setDone({ title: '찜을 삭제했어요', desc: '이 게임의 가격 알림은 더 이상 오지 않아요.' })
        })
    }

    const summary = (
        <div className="watch-summary">
            {game.boxart ? <img src={game.boxart} alt="" /> : <span className="thumb-empty" />}
            <div>
                <p className="watch-title">{game.title}</p>
                <p className="watch-price">현재가 {formatPrice(game.currentPrice)}</p>
                {existing && <p className="watch-price">내 목표가 <strong>{formatPrice(existing.targetPrice)}</strong></p>}
            </div>
        </div>
    )

    let body
    if (!loggedIn) {
        body = (
            <>
                {summary}
                <p className="modal-desc">찜하려면 로그인이 필요합니다.</p>
                <Link to="/login" className="auth-submit auth-link-button">로그인하기</Link>
            </>
        )
    } else if (done) {
        // 완료 화면: 결과를 가운데에 크게 보여 주고, 버튼은 "계속 둘러보기(보조) / 찜 목록 보기(주)" 두 개를 나란히 둠
        body = (
            <div className="watch-done">
                <span className="watch-done-icon" aria-hidden="true">✓</span>
                <p className="watch-done-title" role="status">{done.title}</p>
                <p className="watch-done-desc">
                    <strong>{game.title}</strong>
                    <br />
                    {done.desc}
                </p>
                <div className="modal-actions">
                    <button type="button" className="btn-secondary" onClick={onClose}>계속 둘러보기</button>
                    <Link to="/watchlist" className="btn-primary">내 찜 목록</Link>
                </div>
            </div>
        )
    } else {
        body = (
            <form onSubmit={handleSubmit} noValidate>
                {summary}
                {/* 삭제 확인 중에는 목표가 입력이 필요 없어서 숨김 */}
                {!confirmingDelete && (
                    <>
                        <div className="auth-label-row">
                            <label htmlFor="watch-target">{existing ? '목표가 수정 (원)' : '목표가 (원)'}</label>
                        </div>
                        <input
                            id="watch-target"
                            ref={inputRef}
                            className={`auth-input${price !== '' && !valid ? ' invalid' : ''}`}
                            type="text"
                            inputMode="numeric"
                            placeholder="예: 5000"
                            value={price}
                            onChange={(e) => {
                                setPrice(e.target.value.replace(/\D/g, '')) // 숫자만 입력되게 함
                                setError('')
                            }}
                        />
                        {/* 슬라이더(정가를 알 때만)와 현재가 되돌리기 배지를 한 줄에 둠. 정가를 모르는 찜 목록 화면에서는 배지만 보임 */}
                        {(regularPrice != null || game.currentPrice != null) && (
                            <div className="discount-slider">
                                <div className="slider-row">
                                    {regularPrice != null && (
                                        <input
                                            type="range"
                                            min={0}
                                            max={100}
                                            step={1}
                                            value={sliderPercent}
                                            aria-label="정가 대비 목표가 비율"
                                            onChange={(e) => {
                                                const percent = Number(e.target.value)
                                                const next = Math.max(PRICE_UNIT, Math.floor((regularPrice * percent) / 100 / PRICE_UNIT) * PRICE_UNIT)
                                                setPrice(String(next))
                                                setError('')
                                            }}
                                        />
                                    )}
                                    {game.currentPrice != null && (
                                        <button
                                            type="button"
                                            className="reset-badge"
                                            title="현재가로 초기화"
                                            aria-label="현재가로 초기화"
                                            disabled={price === String(game.currentPrice)}
                                            onClick={() => { setPrice(String(game.currentPrice)); setError('') }}
                                        >
                                            ↺ 현재가
                                        </button>
                                    )}
                                </div>
                                {regularPrice != null && <p className="discount-label">{sliderLabel}</p>}
                            </div>
                        )}
                        <p className={`modal-message ${error || (price !== '' && !valid) ? 'error' : 'muted'}`} role="status">
                            {error ||
                                (price !== '' && !valid
                                    ? `1원부터 ${MAX_PRICE.toLocaleString('ko-KR')}원까지 입력할 수 있어요`
                                    : '가격이 이 금액 이하로 내려가면 메일로 알려 드려요')}
                        </p>
                    </>
                )}
                {existing ? (
                    confirmingDelete ? (
                        // 삭제 확인: 실수로 눌러도 되돌릴 수 있게 한 번 더 물어봄
                        <div className="delete-confirm">
                            <p>이 게임의 찜을 삭제할까요? 가격 알림도 더 이상 오지 않아요.</p>
                            <div className="modal-actions">
                                <button type="button" className="btn-secondary" onClick={() => setConfirmingDelete(false)} disabled={submitting}>
                                    아니요
                                </button>
                                <button type="button" className="btn-danger-solid" onClick={handleRemove} disabled={submitting}>
                                    {submitting ? <><BusySpinner />삭제 중</> : '삭제하기'}
                                </button>
                            </div>
                        </div>
                    ) : (
                        <div className="modal-actions">
                            <button type="button" className="btn-danger-solid" onClick={() => setConfirmingDelete(true)} disabled={submitting}>
                                찜 삭제
                            </button>
                            <button type="submit" className="btn-primary" disabled={!valid || !changed || submitting}>
                                {submitting ? <><BusySpinner />처리 중</> : '목표가 수정'}
                            </button>
                        </div>
                    )
                ) : (
                    <button type="submit" className="auth-submit" disabled={!valid || submitting}>
                        {submitting ? <><BusySpinner />찜하는 중</> : '찜하기'}
                    </button>
                )}
            </form>
        )
    }

    return (
        <Modal title={existing && !done ? '찜한 게임' : '찜하기'} onClose={onClose}>
            {body}
        </Modal>
    )
}
