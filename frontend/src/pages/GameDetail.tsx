import {type SyntheticEvent, useEffect, useState} from 'react'
import {useNavigate, useParams} from 'react-router-dom'
import { getGameDetail } from '../api/games'
import type { GameDetail as GameDetailType } from '../api/games'
import {getErrorMessage, isUnauthorized} from '../api/client'
import PriceChart from "../components/PriceChart.tsx";
import {addWatch} from "../api/watchlist.ts";

export default function GameDetail() {
    const navigate = useNavigate()
    const { itadId } = useParams() // 주소의 /games/:itadId 부분
    const [game, setGame] = useState<GameDetailType | null>(null)
    const [error, setError] = useState('')
    const [targetPrice, setTargetPrice] = useState('')
    const [message, setMessage] = useState('') // 찜 결과 안내

    const handleWatch = async (e: SyntheticEvent) => {
        e.preventDefault()
        setMessage('')
        try {
            await addWatch(game!.itadId, Number(targetPrice))
            setMessage('찜 목록에 추가했습니다.')
        } catch (err) {
            if (isUnauthorized(err)) {
                navigate('/login') // 로그인 안 했으면 로그인 화면으로
                return
            }
            setMessage(getErrorMessage(err))
        }
    }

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

    if (error) return <p style={{ color: 'red' }}>{error}</p>
    if (!game) return <p>불러오는 중...</p>

    return (
        <div>
            {game.boxart && <img src={game.boxart} alt="" width={120} />}
            <h1>{game.title}</h1>
            <p>현재가 {game.currentPrice ?? '정보 없음'} (-{game.discountRate ?? 0}%)</p>
            <p>
                역대 최저가: 전체 {game.historyLow?.all ?? '-'} / 1년 {game.historyLow?.year1 ?? '-'} / 3개월 {game.historyLow?.month3 ?? '-'}
            </p>
            <form onSubmit={handleWatch}>
                <input
                    type="number"
                    placeholder="목표가"
                    value={targetPrice}
                    onChange={(e) => setTargetPrice(e.target.value)}
                />
                <button type="submit">찜하기</button>
            </form>
            {message && <p>{message}</p>}

            <h2>가격 변동</h2>
            <PriceChart history={game.priceHistory} />
            <ul>
                {game.priceHistory.map((item) => (
                    <li key={item.changedAt}>
                        {item.changedAt} / {item.price ?? '-'} (정가 {item.regularPrice ?? '-'}, -{item.discountRate ?? 0}%)
                    </li>
                ))}
            </ul>
        </div>
    )
}