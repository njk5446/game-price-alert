import { ErrorState, Loading } from '../components/Status'
import { useEffect, useState } from 'react'
import {getMyWatchlist, removeWatch, updateTargetPrice} from '../api/watchlist'
import type { Watchlist } from '../api/watchlist'
import { getErrorMessage } from '../api/client'

export default function WatchlistPage() {
    const [items, setItems] = useState<Watchlist[]>([])
    const [error, setError] = useState('')            // 목록 불러오기 오류
    const [loading, setLoading] = useState(true)      // 처음 불러오는 중
    const [editingId, setEditingId] = useState<number | null>(null) // 수정 중인 찜
    const [editValue, setEditValue] = useState('')
    const [message, setMessage] = useState('')        // 수정 오류 안내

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

    const startEdit = (item: Watchlist) => {
        setEditingId(item.watchlistId)
        setEditValue(String(item.targetPrice))
        setMessage('')
    }

    const handleSave = async (item: Watchlist) => {
        setMessage('')
        try {
            await updateTargetPrice(item.watchlistId, Number(editValue))
            setItems(await getMyWatchlist()) // 저장 후 목록을 다시 불러옴
            setEditingId(null)
        } catch (err) {
            setMessage(getErrorMessage(err))
        }
    }

    const handleRemove = async (item: Watchlist) => {
        if (!window.confirm(`'${item.title}' 찜을 삭제할까요?`)) return // 실수로 누르는 것을 막기 위한 확인
        setMessage('')
        try {
            await removeWatch(item.watchlistId)
            setItems(await getMyWatchlist())
        } catch (err) {
            setMessage(getErrorMessage(err))
        }
    }

    if (error) return <ErrorState message={error} />
    if (loading) return <Loading />

    return (
        <div>
            <h1>내 찜 목록</h1>
            {message && <p style={{ color: 'red' }}>{message}</p>}
            <ul>
                {items.map((item) => (
                    <li key={item.watchlistId}>
                        {item.title} / 현재가 {item.currentPrice ?? '확인 전'} / 목표가{' '}
                        {editingId === item.watchlistId ? (
                            <>
                                <input type="number" value={editValue} onChange={(e) => setEditValue(e.target.value)} />
                                <button onClick={() => handleSave(item)}>저장</button>
                                <button onClick={() => setEditingId(null)}>취소</button>
                            </>
                        ) : (
                            <>
                                {item.targetPrice} <button onClick={() => startEdit(item)}>수정</button>
                                <button onClick={() => handleRemove(item)}>삭제</button>
                            </>
                        )}
                    </li>
                ))}
            </ul>
        </div>
    )
}