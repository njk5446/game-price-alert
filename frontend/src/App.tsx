import { Routes, Route } from 'react-router-dom'
import Login from './pages/Login'
import WatchlistPage from './pages/WatchlistPage'
import Home from './pages/Home'
import GameDetail from "./pages/GameDetail.tsx";
import Signup from "./pages/Signup.tsx";
import ForgotPassword from "./pages/ForgotPassword.tsx";
import NavBar from "./components/NavBar.tsx";
import RequireAuth from "./components/RequireAuth.tsx";
import Account from "./pages/Account.tsx";
import AccountDeleted from "./pages/AccountDeleted.tsx";

export default function App() {
  return (
    <>
      <NavBar />
      <Routes>
        <Route path="/" element={<Home />} />
        <Route path="/login" element={<Login />} />
        <Route path="/signup" element={<Signup />} />
        <Route path="/forgot-password" element={<ForgotPassword />} />
        <Route path="/watchlist" element={
          <RequireAuth>
            <WatchlistPage />
          </RequireAuth>
          }
        />
        <Route path="/account" element={
          <RequireAuth>
            <Account />
          </RequireAuth>
          }
        />
        <Route path="/account/deleted" element={<AccountDeleted />} />
        <Route path="/games/:itadId" element={<GameDetail />} />
      </Routes>
    </>
  )
}