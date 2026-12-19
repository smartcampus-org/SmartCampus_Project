import { useNavigate, Link, useLocation } from 'react-router-dom'
import { authAPI } from '../services/api'
import NotificationBell from './NotificationBell'

export default function Navbar() {
  const navigate  = useNavigate()
  const location  = useLocation()

  const user = (() => {
    try { return JSON.parse(localStorage.getItem('user')) } catch { return null }
  })()

  const initials = user
    ? (user.firstName?.[0] || user.email?.[0] || '?').toUpperCase()
    : '?'

  const roleBadgeClass = {
    ADMIN:      'badge-admin',
    ETUDIANT:   'badge-etudiant',
    PERSONNEL:  'badge-personnel',
    PROFESSEUR: 'badge-professeur',
  }[user?.role] || 'badge-etudiant'

  const dashboardPath = {
    ADMIN:      '/dashboard/admin',
    ETUDIANT:   '/dashboard/etudiant',
    PERSONNEL:  '/dashboard/personnel',
    PROFESSEUR: '/dashboard/professeur',
  }[user?.role] || '/dashboard'

  const handleLogout = async () => {
    try { await authAPI.logout() } catch { /* ignore */ }
    localStorage.removeItem('token')
    localStorage.removeItem('user')
    navigate('/login')
  }

  /** Renvoie true si le path courant commence par le préfixe donné. */
  const isActive = prefix => location.pathname.startsWith(prefix)

  const linkStyle = active => ({
    fontSize: 13,
    fontWeight: active ? 600 : 500,
    color: active ? 'var(--accent-text)' : 'var(--gray-600)',
    textDecoration: 'none',
    whiteSpace: 'nowrap',
    padding: '7px 11px',
    borderRadius: 999,
    background: active ? 'var(--primary-light)' : 'transparent',
    transition: 'background 0.15s, color 0.15s',
  })

  return (
    <nav className="navbar">
      {/* Logo */}
      <Link to={dashboardPath} className="navbar-brand">
        <span style={{ fontSize: 22 }}>🎓</span>
        <span>SmartCampus</span>
      </Link>

      {/* Liens de navigation */}
      <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'center', flexWrap: 'wrap', gap: 2, flex: 1, minWidth: 0, padding: '8px 0' }}>
        <Link to={dashboardPath} style={linkStyle(location.pathname === dashboardPath)}>
          Tableau de bord
        </Link>
        <Link to="/rooms" style={linkStyle(isActive('/rooms'))}>
          🚪 Salles
        </Link>
        <Link to="/buildings" style={linkStyle(isActive('/buildings'))}>
          🏢 Bâtiments
        </Link>
        {/* Lien Équipements — PERSONNEL uniquement */}
        {user?.role === 'PERSONNEL' && (
          <Link to="/equipements" style={linkStyle(isActive('/equipements'))}>
            🖥️ Équipements
          </Link>
        )}
        {/* D3 — Demandes à valider : PERSONNEL uniquement */}
        {user?.role === 'PERSONNEL' && (
          <Link to="/demandes-reservations" style={linkStyle(isActive('/demandes-reservations'))}>
            ✅ Demandes
          </Link>
        )}
        {/* D7 — Réservations : tous les rôles sauf l'Administrateur */}
        {user?.role !== 'ADMIN' && (
          <>
            <Link to="/mes-reservations" style={linkStyle(isActive('/mes-reservations'))}>
              📅 Mes réservations
            </Link>
            <Link to="/historique-reservations" style={linkStyle(isActive('/historique-reservations'))}>
              🗂️ Historique
            </Link>
          </>
        )}
        {/* Sprint 4 — Signalements */}
        {(user?.role === 'ETUDIANT' || user?.role === 'PROFESSEUR') && (
          <Link to="/mes-signalements" style={linkStyle(isActive('/mes-signalements'))}>
            ⚠️ Signalements
          </Link>
        )}
        {user?.role === 'PERSONNEL' && (
          <Link to="/signalements" style={linkStyle(isActive('/signalements'))}>
            🛠️ Signalements
          </Link>
        )}
        {/* Sprint 4 — Administration */}
        {user?.role === 'ADMIN' && (
          <>
            <Link to="/admin/users" style={linkStyle(isActive('/admin/users'))}>
              👥 Utilisateurs
            </Link>
            <Link to="/admin/journal" style={linkStyle(isActive('/admin/journal'))}>
              🛡️ Journal
            </Link>
            {/* Sprint 5 — Statistiques et paramètres */}
            <Link to="/admin/stats" style={linkStyle(isActive('/admin/stats'))}>
              📊 Stats
            </Link>
            <Link to="/admin/settings" style={linkStyle(isActive('/admin/settings'))}>
              ⚙️ Paramètres
            </Link>
          </>
        )}
        <Link to="/profile" style={linkStyle(isActive('/profile'))}>
          Mon profil
        </Link>
      </div>

      {/* Utilisateur + déconnexion */}
      <div className="navbar-actions">
        {/* Sprint 4 — NOTIF : cloche */}
        <NotificationBell />
        <div className="navbar-user">
          <div className="avatar">{initials}</div>
          <div style={{ display: 'flex', flexDirection: 'column', lineHeight: 1.3 }}>
            <span style={{ fontWeight: 600, color: 'var(--gray-800)', fontSize: 13, whiteSpace: 'nowrap', maxWidth: 140, overflow: 'hidden', textOverflow: 'ellipsis' }}>
              {user?.firstName
                ? `${user.firstName} ${user.lastName || ''}`
                : user?.email?.split('@')[0] || 'Utilisateur'}
            </span>
            <span className={`badge ${roleBadgeClass}`} style={{ fontSize: 11, padding: '1px 8px' }}>
              {user?.role || '—'}
            </span>
          </div>
        </div>

        <button
          onClick={handleLogout}
          className="btn btn-outline"
          style={{ width: 'auto', padding: '8px 16px', fontSize: 13, whiteSpace: 'nowrap' }}
        >
          Déconnexion
        </button>
      </div>
    </nav>
  )
}
