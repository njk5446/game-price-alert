import { Link } from 'react-router-dom'
import type { GameListItem } from '../api/games'
import { discountTier, flagLabel, formatPrice } from '../format'

interface Props {
    game: GameListItem
    watched: boolean // 내가 찜한 게임이면 하트를 채움
    onHeart: (game: GameListItem) => void // 하트를 눌렀을 때 (찜 모달은 부모가 띄움)
}

// 게임 카드 한 장: 홈의 할인 목록과 검색 결과가 같이 씀
export default function GameCard({ game, watched, onHeart }: Props) {
    const onSale = game.discountRate != null && game.discountRate > 0
    return (
        <li>
            {/* 하트는 링크 안이 아니라 옆에 둠: 링크 안에 버튼을 넣을 수 없고, 누르면 상세로 넘어가 버리기 때문 */}
            <button
                type="button"
                className={`heart${watched ? ' on' : ''}`}
                aria-label={watched ? `${game.title} 찜한 게임` : `${game.title} 찜하기`}
                aria-pressed={watched}
                onClick={() => onHeart(game)}
            >
                <svg width="20" height="20" viewBox="0 0 24 24" aria-hidden="true">
                    <path
                        d="M12 21s-7.5-4.6-9.6-9.2C.9 8.3 2.7 4.5 6.3 4.5c2 0 3.5 1.1 4.2 2.4h3c.7-1.3 2.2-2.4 4.2-2.4 3.6 0 5.4 3.8 3.9 7.3C19.5 16.4 12 21 12 21z"
                        fill="currentColor"
                        strokeWidth="1.8"
                        strokeLinejoin="round"
                    />
                </svg>
            </button>
            {/* 카드 전체가 링크: 제목만이 아니라 어디를 눌러도 상세로 이동 (모바일에서 누르기 쉽게) */}
            <Link className="game-card" to={`/games/${game.itadId}`}>
                {/* 표지 위에 할인율과 최저가 배지를 겹쳐 올려서 가장 먼저 눈에 들어오게 함 */}
                <div className="game-card-cover">
                    {game.boxart ? <img src={game.boxart} alt="" loading="lazy" /> : <span className="thumb-empty" />}
                    {onSale && (
                        <span className="badge cover-badge-top" data-tier={discountTier(game.discountRate!)}>-{game.discountRate}%</span>
                    )}
                    {flagLabel(game.flag) && <span className="flag-badge" data-flag={game.flag}>{flagLabel(game.flag)}</span>}
                </div>
                <div className="game-card-info">
                    <span className="game-card-title">{game.title}</span>
                    <div className="game-card-price">
                        {/* 정가에 줄을 그어 할인된 현재가와 한눈에 비교되게 함 */}
                        {game.regularPrice != null && game.regularPrice !== game.currentPrice && (
                            <s className="price-regular">{formatPrice(game.regularPrice)}</s>
                        )}
                        {/* 검색 결과에는 스팀에서 팔지 않는 게임도 있어서 가격이 없을 수 있음 */}
                        {game.currentPrice != null
                            ? <strong>{formatPrice(game.currentPrice)}</strong>
                            : <span className="price-none">스팀 판매 정보 없음</span>}
                    </div>
                </div>
            </Link>
        </li>
    )
}
