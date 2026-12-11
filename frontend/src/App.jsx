import { BrowserRouter, Routes, Route, Navigate } from 'react-router-dom'

// ── Auth ──────────────────────────────────────────────────
import Home            from './pages/Home'
import Login           from './pages/Login'
import Register        from './pages/Register'
import Profile         from './pages/Profile'
import ForgotPassword  from './pages/ForgotPassword'
import ResetPassword   from './pages/ResetPassword'

// ── Dashboards ────────────────────────────────────────────
import Dashboard           from './pages/Dashboard'
import DashboardAdmin      from './pages/DashboardAdmin'
import DashboardEtudiant   from './pages/DashboardEtudiant'
import DashboardPersonnel  from './pages/DashboardPersonnel'
import DashboardProfesseur from './pages/DashboardProfesseur'

// ── Sprint 2 — Salles & Bâtiments ─────────────────────────
import Rooms       from './pages/Rooms'
import RoomDetail  from './pages/RoomDetail'
import RoomManage  from './pages/RoomManage'
import Buildings   from './pages/Buildings'
import Equipements from './pages/Equipements'

// ── Sprint 3 — Réservations ───────────────────────────────
import MesReservations       from './pages/MesReservations'
import HistoriqueReservations from './pages/HistoriqueReservations'

// ─────────────────────────────────────────────────────────
// Guards
// ─────────────────────────────────────────────────────────

/** Redirige vers /login si aucun token n'est présent. */
function PrivateRoute({ children }) {
  const token = localStorage.getItem('token')
  return token ? children : <Navigate to="/login" replace />
}

/** Redirige vers /dashboard si le rôle ne correspond pas. */
function RoleRoute({ role, children }) {
  const token = localStorage.getItem('token')
  if (!token) return <Navigate to="/login" replace />
  const user = (() => {
    try { return JSON.parse(localStorage.getItem('user')) } catch { return null }
  })()
  if (user?.role !== role) return <Navigate to="/dashboard" replace />
  return children
}

/**
 * Protège les routes d'écriture (création / modification).
 * Seuls ADMIN et PERSONNEL sont autorisés.
 * Les autres rôles sont renvoyés vers la liste des salles.
 */
function AdminRoute({ children }) {
  const token = localStorage.getItem('token')
  if (!token) return <Navigate to="/login" replace />
  const user = (() => {
    try { return JSON.parse(localStorage.getItem('user')) } catch { return null }
  })()
  const allowed = user?.role === 'ADMIN' || user?.role === 'PERSONNEL'
  return allowed ? children : <Navigate to="/rooms" replace />
}

// ─────────────────────────────────────────────────────────
// Router
// ─────────────────────────────────────────────────────────

export default function App() {
  return (
    <BrowserRouter>
      <Routes>

        {/* ── Pages publiques ───────────────────────────── */}
        <Route path="/"                element={<Home />} />
        <Route path="/login"           element={<Login />} />
        <Route path="/register"        element={<Register />} />
        <Route path="/forgot-password" element={<ForgotPassword />} />
        <Route path="/reset-password"  element={<ResetPassword />} />

        {/* ── Pages protégées (token requis) ────────────── */}
        <Route path="/profile"
          element={<PrivateRoute><Profile /></PrivateRoute>}
        />
        <Route path="/dashboard"
          element={<PrivateRoute><Dashboard /></PrivateRoute>}
        />

        {/* ── Dashboards par rôle ───────────────────────── */}
        <Route path="/dashboard/admin"
          element={<RoleRoute role="ADMIN"><DashboardAdmin /></RoleRoute>}
        />
        <Route path="/dashboard/etudiant"
          element={<RoleRoute role="ETUDIANT"><DashboardEtudiant /></RoleRoute>}
        />
        <Route path="/dashboard/personnel"
          element={<RoleRoute role="PERSONNEL"><DashboardPersonnel /></RoleRoute>}
        />
        <Route path="/dashboard/professeur"
          element={<RoleRoute role="PROFESSEUR"><DashboardProfesseur /></RoleRoute>}
        />

        {/* ── Sprint 2 — Catalogue des salles ───────────── */}
        {/* IMPORTANT : /rooms/new DOIT être avant /rooms/:id
            sinon React Router capture "new" comme un id numérique */}

        {/* Écriture : ADMIN et PERSONNEL uniquement */}
        <Route path="/rooms/new"
          element={<AdminRoute><RoomManage /></AdminRoute>}
        />
        <Route path="/rooms/:id/edit"
          element={<AdminRoute><RoomManage /></AdminRoute>}
        />

        {/* Lecture : tous les utilisateurs connectés */}
        <Route path="/rooms"
          element={<PrivateRoute><Rooms /></PrivateRoute>}
        />
        <Route path="/rooms/:id"
          element={<PrivateRoute><RoomDetail /></PrivateRoute>}
        />

        {/* ── Sprint 2 — Bâtiments ──────────────────────── */}
        <Route path="/buildings"
          element={<PrivateRoute><Buildings /></PrivateRoute>}
        />

        {/* ── Équipements — PERSONNEL uniquement ───────── */}
        <Route path="/equipements"
          element={<RoleRoute role="PERSONNEL"><Equipements /></RoleRoute>}
        />

        {/* ── Sprint 3 — Réservations (SC-124 / SC-128) ─────── */}
        <Route path="/mes-reservations"
          element={<PrivateRoute><MesReservations /></PrivateRoute>}
        />
        <Route path="/historique-reservations"
          element={<PrivateRoute><HistoriqueReservations /></PrivateRoute>}
        />

        {/* ── Fallback ──────────────────────────────────── */}
        <Route path="*" element={<Navigate to="/" replace />} />

      </Routes>
    </BrowserRouter>
  )
}
