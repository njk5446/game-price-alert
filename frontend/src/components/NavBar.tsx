import { Link, useNavigate } from 'react-router-dom'
import { useAuth } from '../auth/AuthContext'

export default function NavBar() {
    const { me, loading, logout } = useAuth()
    const navigate = useNavigate()

    // 로그아웃 후 홈으로
    const handleLogout = async () => {
        await logout()
        navigate('/')
    }

    return (
        <nav>
            <Link to="/">홈</Link>
            <Link to="/watchlist">내 찜 목록</Link>
            {/* 확인 중에는 우측 메뉴를 숨겨 깜빡임 방지 */}
            {!loading && (me ? (
                <>
                    <span>{me.email}</span>
                    <button onClick={handleLogout}>로그아웃</button>
                </>
            ) : (
                <>
                    <Link to="/login">로그인</Link>
                    <Link to="/signup">회원가입</Link>
                </>
            ))}
        </nav>
    )
}