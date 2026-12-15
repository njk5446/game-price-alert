import { useState } from 'react'
import { Line } from 'react-chartjs-2'
import { Chart as ChartJS, LinearScale, PointElement, LineElement, Tooltip } from 'chart.js'
import type { Plugin } from 'chart.js'
import type { PriceHistoryItem } from '../api/games'
import { formatDate, formatPrice, formatRange } from '../format'

// chart.js는 쓸 부품을 먼저 등록해야 함
ChartJS.register(LinearScale, PointElement, LineElement, Tooltip)

interface Props {
    history: PriceHistoryItem[]
    targetPrice?: number | null // 내 목표가: 있으면 점선으로 그어 할인가와의 거리를 보여 줌
}

// 보여 줄 기간 (일 수, null이면 전체)
// 기본은 전체: 할인가 점만 잇기 때문에 길어도 읽기 쉽고, 역대 최저가가 기간 밖으로 밀려 안 보이는 일을 막음
const RANGES = [
    { label: '3개월', days: 90 },
    { label: '1년', days: 365 },
    { label: '전체', days: null },
] as const
const DEFAULT_DAYS = null

const TEAL = '#2dd4bf'
const GRAY = '#9ca3af' // 정가 기준선: 어두운 배경에서도 눈에 띄도록 밝은 회색
const GOLD = '#fbbf24' // 역대 최저가: 민트 선 위에서 확실히 구분되는 색
const WHITE = '#f3f4f6'
const PINK = '#ff4fa8'
const DAY = 24 * 60 * 60 * 1000

// 할인 한 번: 할인이 시작된 시점의 판매가 (끝은 툴팁의 기간 표시에 씀)
interface Sale {
    start: number
    end: number
    price: number
    rate: number
    ongoing: boolean
}

export default function PriceChart({ history, targetPrice = null }: Props) {
    const [days, setDays] = useState<number | null>(DEFAULT_DAYS)
    const [now] = useState(() => Date.now()) // 기간 계산의 기준 시각: 렌더마다 바뀌지 않게 처음 한 번만 정함

    // 가격이 없는 항목은 빼고 오래된 순으로 정렬
    const all = history
        .filter((item) => item.price !== null)
        .sort((a, b) => new Date(a.changedAt).getTime() - new Date(b.changedAt).getTime())

    if (all.length === 0) return <p className="status-hint">가격 이력이 없어요.</p>

    const since = days == null ? new Date(all[0].changedAt).getTime() : now - days * DAY

    // 정가로 돌아간 구간은 선에서 빼고, 할인한 가격끼리만 이어서 그림
    // 정가가 선에 섞이면 정가와 할인가를 오가는 사각파가 되어서 할인가의 흐름이 묻힘 (정가는 위쪽 점선으로 따로 보여 줌)
    const sales: Sale[] = []
    all.forEach((item, i) => {
        const rate = item.discountRate ?? 0
        if (rate <= 0) return
        const start = new Date(item.changedAt).getTime()
        const end = i + 1 < all.length ? new Date(all[i + 1].changedAt).getTime() : now
        if (end < since) return // 보이는 기간보다 이전에 끝난 할인
        sales.push({ start: Math.max(start, since), end, price: item.price as number, rate, ongoing: i + 1 >= all.length })
    })

    // 정가: 가장 최근 기록의 정가 (위쪽 점선)
    const regular = [...all].reverse().find((item) => item.regularPrice != null)?.regularPrice ?? null

    // 보이는 기간의 최저 할인가를 큰 금색 점으로 표시 (같은 가격이면 가장 최근 한 곳)
    // 이름은 탭에 맞춤: 전체 탭만 "역대 최저가", 1년과 3개월 탭은 카드와 같은 "최근 1년 최저가"처럼 기간을 붙임
    const rangeLow = sales.length > 0 ? Math.min(...sales.map((s) => s.price)) : null
    const minIndex = sales.map((s) => s.price).lastIndexOf(rangeLow ?? -1)
    const hasLow = minIndex !== -1
    const rangeName = RANGES.find((r) => r.days === days)?.label
    const lowLabel = days == null ? '역대 최저가' : `최근 ${rangeName} 최저가`

    // 차트 위에 직접 쓰는 글자: 범례를 찾아보지 않아도 정가와 가장 낮았던 할인이 바로 눈에 들어오게 함
    const startX = since
    const labelPlugin: Plugin<'line'> = {
        id: 'priceLabels',
        afterDatasetsDraw(chart) {
            const { ctx, chartArea } = chart
            ctx.save()
            ctx.font = '600 12px sans-serif'
            // 정가: 점선 바로 위, 오른쪽 끝
            if (regular != null) {
                const line = chart.getDatasetMeta(1).data[0]
                if (line) {
                    ctx.fillStyle = GRAY
                    ctx.textAlign = 'right'
                    ctx.fillText(`정가 ${formatPrice(regular)}`, chartArea.right, line.y - 6)
                }
            }
            // 역대 최저가: 점 위에 가격. 오른쪽 가장자리에 가까우면 글자가 잘리지 않게 오른쪽 정렬
            const point = hasLow ? chart.getDatasetMeta(0).data[minIndex] : null
            if (point) {
                // 점 바로 위에 붙여서, 어두운 바탕의 알약 모양 상자 위에 글자를 맨 위로 덮어 씀
                const text = `${lowLabel} ${formatPrice(rangeLow ?? 0)}`
                ctx.font = '600 10px sans-serif' // 라벨 글자는 작게
                const w = ctx.measureText(text).width + 12
                const h = 18
                // 오른쪽 가장자리에 가까우면 상자가 잘리지 않게 안쪽으로 당김
                const x = Math.min(Math.max(point.x - w / 2, chartArea.left), chartArea.right - w)
                const y = point.y - 14 - h
                ctx.fillStyle = 'rgba(14, 15, 20, 0.7)' // 반투명한 어두운 바탕: 선이 은은하게 비치되 글자는 읽히게 함
                ctx.strokeStyle = 'rgba(251, 191, 36, 0.45)'
                ctx.lineWidth = 1
                ctx.beginPath()
                ctx.roundRect(x, y, w, h, 9)
                ctx.fill()
                ctx.stroke()
                ctx.fillStyle = GOLD
                ctx.textAlign = 'center'
                ctx.textBaseline = 'middle'
                ctx.fillText(text, x + w / 2, y + h / 2 + 0.5)
            }
            ctx.restore()
        },
    }
    const data = {
        datasets: [
            {
                label: '할인가',
                clip: false as const, // 그래프 영역 가장자리의 점이 잘리지 않게 함
                data: sales.map((s) => ({ x: s.start, y: s.price })),
                borderColor: TEAL,
                borderWidth: 2,
                tension: 0, // 직선으로 이음
                pointRadius: sales.map((_, idx) => (idx === minIndex ? 10 : 3)),
                pointHoverRadius: 7,
                pointBackgroundColor: sales.map((_, idx) => (idx === minIndex ? GOLD : TEAL)),
                pointBorderColor: sales.map((_, idx) => (idx === minIndex ? WHITE : TEAL)),
                pointBorderWidth: sales.map((_, idx) => (idx === minIndex ? 3 : 0)),
                fill: false,
            },
            // 정가 기준선
            ...(regular != null
                ? [{ label: '정가', data: [{ x: startX, y: regular }, { x: now, y: regular }], borderColor: GRAY, borderWidth: 1.5, borderDash: [5, 4], pointRadius: 0, pointHoverRadius: 0, fill: false }]
                : []),
            // 내 목표가 점선 (찜한 게임일 때만)
            ...(targetPrice != null
                ? [{ label: '내 목표가', data: [{ x: startX, y: targetPrice }, { x: now, y: targetPrice }], borderColor: PINK, borderWidth: 1.5, borderDash: [6, 5], pointRadius: 0, pointHoverRadius: 0, fill: false }]
                : []),
        ],
    }

    return (
        <div>
            <div className="range-tabs" role="group" aria-label="기간">
                {RANGES.map((r) => (
                    <button key={r.label} type="button" className={`range-tab${days === r.days ? ' active' : ''}`} onClick={() => setDays(r.days)}>
                        {r.label}
                    </button>
                ))}
            </div>
            <div className="chart-box">
                {sales.length === 0 ? (
                    <p className="status-hint">이 기간에는 할인이 없었어요.</p>
                ) : (
                    <Line
                        data={data}
                        key={days ?? "all"} // 기간이 바뀌면 차트를 새로 만듦: 아래 라벨 플러그인은 차트를 만들 때 한 번만 등록되어서, 그대로 두면 이전 기간의 글자가 남음
                        plugins={[labelPlugin]}
                        options={{
                            maintainAspectRatio: false,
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
                                    filter: (item) => item.datasetIndex === 0, // 정가와 목표가 점선은 범례에 이미 있어서 툴팁에서 뺌
                                    callbacks: {
                                        title: (items) => {
                                            const s = sales[items[0].dataIndex]
                                            return formatRange(new Date(s.start).toISOString(), s.ongoing ? null : new Date(s.end).toISOString())
                                        },
                                        label: (item) => {
                                            const s = sales[item.dataIndex]
                                            return `${formatPrice(s.price)} (-${s.rate}%)`
                                        },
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
                                    // 0원부터 그려서 정가 대비 할인 폭이 그대로 보이게 함
                                    min: 0,
                                    suggestedMax: regular != null ? Math.round(regular * 1.05) : undefined,
                                    grid: { color: 'rgba(255,255,255,0.05)' },
                                    border: { display: false },
                                    ticks: { color: '#6b7280', callback: (v) => Number(v).toLocaleString('ko-KR') },
                                },
                            },
                        }}
                    />
                )}
            </div>
            <p className="chart-legend">
                <span><i className="bar teal" />할인가</span>
                {hasLow && <span><i className="ring" />{lowLabel}</span>}
                {regular != null && <span><i className="dash gray" />정가 {formatPrice(regular)}</span>}
                {targetPrice != null && <span><i className="dash" />내 목표가 {formatPrice(targetPrice)}</span>}
            </p>
        </div>
    )
}
