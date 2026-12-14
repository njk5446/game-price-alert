import { useState } from 'react'
import { Line } from 'react-chartjs-2'
import {
    Chart as ChartJS,
    CategoryScale,
    LinearScale,
    PointElement,
    LineElement,
    Filler,
    Tooltip,
} from 'chart.js'
import type { ScriptableContext } from 'chart.js'
import type { PriceHistoryItem } from '../api/games'
import { formatDate, formatPrice } from '../format'

// chart.js는 쓸 부품을 먼저 등록해야 함
ChartJS.register(CategoryScale, LinearScale, PointElement, LineElement, Filler, Tooltip)

interface Props {
    history: PriceHistoryItem[]
    targetPrice?: number | null // 내 목표가: 있으면 점선으로 그어 현재 가격과의 거리를 보여 줌
}

// 보여 줄 기간 (일 수, null이면 전체)
const RANGES = [
    { label: '3개월', days: 90 },
    { label: '1년', days: 365 },
    { label: '전체', days: null },
] as const

const TEAL = '#2dd4bf'
const GOLD = '#fbbf24'
const PINK = '#ff4fa8'
const DAY = 24 * 60 * 60 * 1000

export default function PriceChart({ history, targetPrice = null }: Props) {
    const [days, setDays] = useState<number | null>(null)
    const [now] = useState(() => Date.now()) // 기간 계산의 기준 시각: 렌더마다 바뀌지 않게 처음 한 번만 정함

    // 가격이 없는 항목은 빼고 오래된 순으로 정렬
    const all = history
        .filter((item) => item.price !== null)
        .sort((a, b) => new Date(a.changedAt).getTime() - new Date(b.changedAt).getTime())

    if (all.length === 0) return <p className="status-hint">가격 이력이 없어요.</p>

    // 고른 기간만 보여 줌. 기간 시작 전의 마지막 가격은 그 시점까지 이어진 가격이라 함께 남김
    const since = days == null ? 0 : now - days * DAY
    const firstInRange = all.findIndex((item) => new Date(item.changedAt).getTime() >= since)
    const startIndex = firstInRange === -1 ? all.length - 1 : Math.max(0, firstInRange - 1)
    const points = all.slice(startIndex)

    // 가장 낮았던 지점(보이는 기간 안)을 금색 큰 점으로 표시
    const minPrice = Math.min(...points.map((item) => item.price as number))
    const isMin = (item: PriceHistoryItem) => item.price === minPrice

    const data = {
        labels: points.map((item) => formatDate(item.changedAt)),
        datasets: [
            {
                label: '판매가',
                data: points.map((item) => item.price),
                borderColor: TEAL,
                borderWidth: 2,
                pointRadius: points.map((item) => (isMin(item) ? 6 : points.length > 40 ? 0 : 3)),
                pointHoverRadius: 6,
                pointBackgroundColor: points.map((item) => (isMin(item) ? GOLD : TEAL)),
                pointBorderColor: points.map((item) => (isMin(item) ? GOLD : TEAL)),
                fill: true,
                backgroundColor: (ctx: ScriptableContext<'line'>) => {
                    const { ctx: c, chartArea } = ctx.chart
                    if (!chartArea) return 'transparent'
                    const g = c.createLinearGradient(0, chartArea.top, 0, chartArea.bottom)
                    g.addColorStop(0, 'rgba(45, 212, 191, 0.28)')
                    g.addColorStop(1, 'rgba(45, 212, 191, 0)')
                    return g
                },
            },
            // 내 목표가 점선 (찜한 게임일 때만)
            ...(targetPrice != null
                ? [
                      {
                          label: '내 목표가',
                          data: points.map(() => targetPrice),
                          borderColor: PINK,
                          borderWidth: 1.5,
                          borderDash: [6, 5],
                          pointRadius: 0,
                          pointHoverRadius: 0,
                          fill: false,
                          backgroundColor: 'transparent',
                      },
                  ]
                : []),
        ],
    }

    return (
        <div>
            <div className="range-tabs" role="group" aria-label="기간">
                {RANGES.map((r) => (
                    <button
                        key={r.label}
                        type="button"
                        className={`range-tab${days === r.days ? ' active' : ''}`}
                        onClick={() => setDays(r.days)}
                    >
                        {r.label}
                    </button>
                ))}
            </div>
            <div className="chart-box">
                <Line
                    data={data}
                    options={{
                        maintainAspectRatio: false,
                        interaction: { mode: 'index', intersect: false },
                        plugins: {
                            tooltip: {
                                displayColors: false,
                                backgroundColor: '#0e0f14',
                                borderColor: '#272a36',
                                borderWidth: 1,
                                titleColor: '#9ca3af',
                                bodyColor: '#f3f4f6',
                                padding: 10,
                                callbacks: { label: (item) => formatPrice(item.parsed.y) },
                            },
                        },
                        scales: {
                            x: { grid: { display: false }, ticks: { color: '#6b7280', maxTicksLimit: 6, maxRotation: 0 } },
                            y: {
                                grid: { color: 'rgba(255,255,255,0.05)' },
                                border: { display: false },
                                ticks: { color: '#6b7280', callback: (v) => Number(v).toLocaleString('ko-KR') },
                            },
                        },
                    }}
                />
            </div>
            <p className="chart-legend">
                <span><i className="dot gold" />가장 낮았던 때</span>
                {targetPrice != null && <span><i className="dash" />내 목표가 {formatPrice(targetPrice)}</span>}
            </p>
        </div>
    )
}
