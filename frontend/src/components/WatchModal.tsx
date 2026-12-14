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
}

interface Props {
    game: WatchTarget
    loggedIn: boolean // 로그인 안 했으면 찜 대신 로그인 안내를 보여 줌
    existing?: Watchlist // 이미 찜한 게임이면 그 찜 정보: 새로 찜하는 대신 목표가 수정과 찜 삭제를 보여 줌
    onChange: (itadId: string, item: Watchlist | null) => void // 찜 추가/수정(item) 또는 삭제(null)를 목록에 알림 (하트 표시 갱신용)
    onClose: () => void
    lowestPrice?: number | null // 역대 최저가: 있으면 "역대 최저가로" 빠른 선택을 보여 줌
    startWithDelete?: boolean // true면 삭제 확인 화면으로 바로 시작 (목록의 X 버튼에서 열 때)
}

const MAX_PRICE = 10_000_000 // 터무니없이 큰 값 방지

// 목표가 빠른 선택: 현재가에서 10, 20, 30% 내린 값(10원 단위로 내림)과 역대 최저가. 현재가보다 낮은 것만 보여 줌
function quickTargets(current: number, lowest: number | null) {
    const list = [10, 20, 30].map((p) => ({ label: `-${p}%`, value: Math.floor((current * (100 - p)) / 100 / 10) * 10 }))
    if (lowest != null) list.push({ label: '역대 최저가', value: lowest })
    return list.filter((q, i, arr) => q.value > 0 && q.value < current && arr.findIndex((o) => o.value === q.value) === i)
}

// 찜 모달: 하나의 창에서 찜하기, 목표가 수정, 찜 삭제를 모두 처리함
// 목표가는 새로 찜할 때는 현재가, 이미 찜했을 때는 기존 목표가를 기본값으로 채워서 입력을 줄임
export default function WatchModal({ game, loggedIn, existing, onChange, onClose, lowestPrice = null, startWithDelete = false }: Props) {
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
                        {game.currentPrice != null && (
                            <div className="quick-targets" aria-label="목표가 빠른 선택">
                                {quickTargets(game.currentPrice, lowestPrice).map((q) => (
                                    <button key={q.label} type="button" className={`quick-chip${price === String(q.value) ? ' active' : ''}`} onClick={() => { setPrice(String(q.value)); setError('') }}>
                                        {q.label}
                                    </button>
                                ))}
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
