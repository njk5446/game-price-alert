import { useState } from 'react'
import { Line } from 'react-chartjs-2'
import {
    Chart as ChartJS,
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
ChartJS.register(LinearScale, PointElement, LineElement, Filler, Tooltip)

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
    // 같은 최저가가 여러 번 있으면 가장 최근 한 곳에만 찍음 (전부 찍으면 점이 줄줄이 늘어서 지저분함)
    const minPrice = Math.min(...points.map((item) => item.price as number))
    const minIndex = points.map((item) => item.price).lastIndexOf(minPrice)

    // 가로축을 "기록 순서"가 아닌 실제 시간으로 둠: 같은 가격이 오래 유지된 기간이 그만큼 길게 보임
    // 계단형으로 그림: 가격은 바뀌는 순간에만 변하고 그 사이에는 그대로이므로, 점과 점을 비스듬히 잇지 않음
    // 마지막 가격은 오늘까지 이어진 것이라 오늘 위치에 점을 하나 더 둠
    // 기간 시작 전에 바뀐 가격(함께 남긴 직전 가격)은 기간 시작 위치에서부터 그림
    const clampStart = (t: number) => (days == null ? t : Math.max(t, since))
    const xy = points.map((item) => ({ x: clampStart(new Date(item.changedAt).getTime()), y: item.price as number }))
    const last = xy[xy.length - 1]
    if (last.x < now) xy.push({ x: now, y: last.y })
    const startX = xy[0].x

    const data = {
        datasets: [
            {
                label: '판매가',
                clip: false as const, // 그래프 영역 가장자리의 점이 잘리지 않게 함
                data: xy,
                stepped: 'before' as const, // chart.js에서 'before'는 "다음 점 직전에 꺾임"이라 이전 가격이 다음 변경 시점까지 이어짐 (이름과 달리 이쪽이 맞음)
                borderColor: TEAL,
                borderWidth: 2,
                pointRadius: xy.map((_, idx) => (idx === minIndex ? 6 : 0)),
                pointHoverRadius: 5,
                pointBackgroundColor: xy.map((_, idx) => (idx === minIndex ? GOLD : TEAL)),
                pointBorderColor: xy.map((_, idx) => (idx === minIndex ? GOLD : TEAL)),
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
                          data: [{ x: startX, y: targetPrice }, { x: now, y: targetPrice }],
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
                        // 그래프 가장자리에 걸린 점(오늘 위치의 금색 점 등)이 반쯤 잘리지 않게 바깥에 여백을 둠
                        layout: { padding: { top: 8, right: 10, left: 4 } },
                        interaction: { mode: 'nearest', axis: 'x', intersect: false },
                        plugins: {
                            tooltip: {
                                displayColors: false,
                                backgroundColor: '#0e0f14',
                                borderColor: '#272a36',
                                borderWidth: 1,
                                titleColor: '#9ca3af',
                                bodyColor: '#f3f4f6',
                                padding: 10,
                                filter: (item) => item.datasetIndex === 0, // 목표가 점선은 설명에 이미 있어서 툴팁에서 뺌
                                callbacks: {
                                    title: (items) => formatDate(new Date(items[0].parsed.x as number).toISOString()),
                                    label: (item) => formatPrice(item.parsed.y),
                                },
                            },
                        },
                        scales: {
                            x: {
                                type: 'linear',
                                min: startX,
                                max: now,
                                grid: { display: false },
                                ticks: { color: '#6b7280', maxTicksLimit: 6, maxRotation: 0, callback: (v) => formatDate(new Date(Number(v)).toISOString()) },
                            },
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
