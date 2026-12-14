import { Link, NavLink, useNavigate } from 'react-router-dom'
import { useAuth } from '../auth/AuthContext'

// 메뉴 앞에 붙는 작은 아이콘 (글자와 같은 색을 따라감)
const Icon = ({ children }: { children: React.ReactNode }) => (
    <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
        {children}
    </svg>
)

export default function NavBar() {
    const { me, loading, logout } = useAuth()
    const navigate = useNavigate()

    // 로그아웃 후 홈으로
    const handleLogout = async () => {
        await logout()
        navigate('/')
    }

    return (
        <nav className="topnav">
            <div className="nav-menu">
                {/* 지금 보고 있는 메뉴는 active 클래스로 강조됨 (홈은 end로 다른 주소에서 켜지지 않게 함) */}
                <NavLink to="/" end className="nav-item" aria-label="홈">
                    <Icon>
                        <path d="M3 11l9-8 9 8" />
                        <path d="M5 10v10h14V10" />
                    </Icon>
                    <span>홈</span>
                </NavLink>
                <NavLink to="/watchlist" className="nav-item" aria-label="내 찜 목록">
                    <Icon>
                        <path d="M12 21s-7-4.6-9.3-9A5.4 5.4 0 0 1 12 6.6 5.4 5.4 0 0 1 21.3 12C19 16.4 12 21 12 21z" />
                    </Icon>
                    <span>내 찜 목록</span>
                </NavLink>
            </div>

            {/* 로고는 가운데에 둠 (양옆을 같은 너비로 잡는 3칸 배치) */}
            <Link to="/" className="brand" aria-label="GG Alert 홈">
                {/* 과녁에 화살: 목표가를 정해 두고, 그 가격에 맞으면 알려 준다는 뜻 */}
                <svg className="brand-mark" width="40" height="40" viewBox="0 0 48 48" fill="none" aria-hidden="true">
                    <circle cx="22" cy="27" r="14" stroke="#2dd4bf" strokeWidth="3.5" />
                    <circle cx="22" cy="27" r="7" stroke="#2dd4bf" strokeWidth="3.5" />
                    <circle cx="22" cy="27" r="2.6" fill="#ff4fa8" />
                    <path d="M39 8 L25 24" stroke="#ff4fa8" strokeWidth="3.5" strokeLinecap="round" />
                    <path d="M31 7 H40 V16" stroke="#ff4fa8" strokeWidth="3.5" strokeLinecap="round" strokeLinejoin="round" />
                </svg>
                <span className="brand-gg">GG</span>
                <span className="brand-deals">Alert</span>
            </Link>

            {/* 확인 중에는 우측 메뉴를 숨겨 깜빡임 방지 */}
            <div className="nav-right">
                {!loading && (me ? (
                    <>
                        <Link to="/account" className="nav-user" title="내 계정" aria-label="내 계정">
                            <span className="nav-avatar" aria-hidden="true">
                                <svg width="18" height="18" viewBox="0 0 24 24" fill="currentColor">
                                    <circle cx="12" cy="8" r="4" />
                                    <path d="M4 20c0-4 3.6-6.5 8-6.5s8 2.5 8 6.5z" />
                                </svg>
                            </span>
                            <span className="nav-email">{me.email}</span>
                        </Link>
                        <button type="button" className="nav-logout" onClick={handleLogout}>로그아웃</button>
                    </>
                ) : (
                    // 회원가입은 로그인 화면 아래 링크로 들어가게 하고, 메뉴에는 로그인만 둠
                    <Link to="/login" className="nav-login">로그인</Link>
                ))}
            </div>
        </nav>
    )
}
