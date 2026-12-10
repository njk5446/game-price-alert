import { Line } from 'react-chartjs-2'
import {
    Chart as ChartJS,
    CategoryScale,
    LinearScale,
    PointElement,
    LineElement,
    Tooltip,
} from 'chart.js'
import type { PriceHistoryItem } from '../api/games'

// chart.js는 쓸 부품을 먼저 등록해야 함
ChartJS.register(CategoryScale, LinearScale, PointElement, LineElement, Tooltip)

interface Props {
    history: PriceHistoryItem[]
}

export default function PriceChart({ history }: Props) {
    // 가격이 없는 항목은 빼고 오래된 순으로 정렬
    const points = history
        .filter((item) => item.price !== null)
        .sort((a, b) => new Date(a.changedAt).getTime() - new Date(b.changedAt).getTime())

    if (points.length === 0) return <p>가격 이력이 없습니다.</p>

    const data = {
        labels: points.map((item) => item.changedAt.slice(0, 10)), // 날짜만
        datasets: [
            {
                label: '판매가',
                data: points.map((item) => item.price),
            },
        ],
    }

    return <Line data={data} />
}