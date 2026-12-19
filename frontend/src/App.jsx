import { BrowserRouter, Routes, Route, Navigate } from 'react-router-dom'

// ── Auth ──────────────────────────────────────────────────
import Home            from './pages/Home'
import Login           from './pages/Login'
import Profile         from './pages/Profile'
import ForgotPassword  from './pages/ForgotPassword'
import ResetPassword   from './pages/ResetPassword'

// ── Dashboards ────────────────────────────────────────────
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
import DemandesReservations from './pages/DemandesReservations'
import HistoriqueReservations from './pages/HistoriqueReservations'

// ── Sprint 4 — Notifications, signalements, administration ──
import Notifications   from './pages/Notifications'
import MesSignalements from './pages/MesSignalements'
import Signalements    from './pages/Signalements'
import AdminUsers      from './pages/AdminUsers'
import AdminUserDetail from './pages/AdminUserDetail'
import AdminJournal    from './pages/AdminJournal'
// Sprint 5
import AdminSettings   from './pages/AdminSettings'
import AdminStats      from './pages/AdminStats'
import VerifyEmail     from './pages/VerifyEmail'

// ─────────────────────────────────────────────────────────
// Guards
// ─────────────────────────────────────────────────────────

/** /dashboard : redirige vers le tableau de bord du rôle connecté. */
const DASHBOARD_BY_ROLE = {
  ADMIN:      '/dashboard/admin',
  ETUDIANT:   '/dashboard/etudiant',
  PERSONNEL:  '/dashboard/personnel',
  PROFESSEUR: '/dashboard/professeur',
}

function DashboardRedirect() {
  const token = localStorage.getItem('token')
  const user = (() => {
    try { return JSON.parse(localStorage.getItem('user')) } catch { return null }
  })()
  const target = token && DASHBOARD_BY_ROLE[user?.role]
  if (!target) {
    localStorage.removeItem('token')
    localStorage.removeItem('user')
    return <Navigate to="/login" replace />
  }
  return <Navigate to={target} replace />
}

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

/** Sprint 4 — Comme RoleRoute, pour plusieurs rôles. */
function RolesRoute({ roles, children }) {
  const token = localStorage.getItem('token')
  if (!token) return <Navigate to="/login" replace />
  const user = (() => {
    try { return JSON.parse(localStorage.getItem('user')) } catch { return null }
  })()
  if (!roles.includes(user?.role)) return <Navigate to="/dashboard" replace />
  return children
}

/**
 * Protège les routes d'écriture du catalogue (création / modification).
 * D7 — Seul le PERSONNEL gère les salles ; l'Administrateur supervise sans gérer le catalogue.
 * Les autres rôles sont renvoyés vers la liste des salles.
 */
function AdminRoute({ children }) {
  const token = localStorage.getItem('token')
  if (!token) return <Navigate to="/login" replace />
  const user = (() => {
    try { return JSON.parse(localStorage.getItem('user')) } catch { return null }
  })()
  const allowed = user?.role === 'PERSONNEL'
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
        <Route path="/forgot-password" element={<ForgotPassword />} />
        <Route path="/reset-password"  element={<ResetPassword />} />
        <Route path="/verify-email"    element={<VerifyEmail />} />

        {/* ── Pages protégées (token requis) ────────────── */}
        <Route path="/profile"
          element={<PrivateRoute><Profile /></PrivateRoute>}
        />
        <Route path="/dashboard" element={<DashboardRedirect />} />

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
        {/* D3 — Validation des demandes des étudiants par le Personnel */}
        <Route path="/demandes-reservations"
          element={<RoleRoute role="PERSONNEL"><DemandesReservations /></RoleRoute>}
        />
        <Route path="/historique-reservations"
          element={<PrivateRoute><HistoriqueReservations /></PrivateRoute>}
        />

        {/* ── Sprint 4 — Notifications (tous les rôles) ─── */}
        <Route path="/notifications"
          element={<PrivateRoute><Notifications /></PrivateRoute>}
        />

        {/* ── Sprint 4 — Signalements ───────────────────── */}
        <Route path="/mes-signalements"
          element={<RolesRoute roles={['ETUDIANT', 'PROFESSEUR']}><MesSignalements /></RolesRoute>}
        />
        <Route path="/signalements"
          element={<RoleRoute role="PERSONNEL"><Signalements /></RoleRoute>}
        />

        {/* ── Sprint 4 — Administration ─────────────────── */}
        <Route path="/admin/users"
          element={<RoleRoute role="ADMIN"><AdminUsers /></RoleRoute>}
        />
        <Route path="/admin/users/:id"
          element={<RoleRoute role="ADMIN"><AdminUserDetail /></RoleRoute>}
        />
        <Route path="/admin/journal"
          element={<RoleRoute role="ADMIN"><AdminJournal /></RoleRoute>}
        />

        {/* ── Sprint 5 — Paramètres et statistiques ─────── */}
        <Route path="/admin/settings"
          element={<RoleRoute role="ADMIN"><AdminSettings /></RoleRoute>}
        />
        <Route path="/admin/stats"
          element={<RoleRoute role="ADMIN"><AdminStats /></RoleRoute>}
        />

        {/* ── Fallback ──────────────────────────────────── */}
        <Route path="*" element={<Navigate to="/" replace />} />

      </Routes>
    </BrowserRouter>
  )
}
