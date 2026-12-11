import { useNavigate, Link, useLocation } from 'react-router-dom'
import { authAPI } from '../services/api'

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
    fontSize: 14,
    fontWeight: active ? 600 : 500,
    color: active ? 'var(--primary)' : 'var(--gray-600)',
    textDecoration: 'none',
    padding: '6px 12px',
    borderRadius: 8,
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
      <div style={{ display: 'flex', alignItems: 'center', gap: 4 }}>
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
        {/* Lien Mes réservations — tous les utilisateurs connectés */}
        <Link to="/mes-reservations" style={linkStyle(isActive('/mes-reservations'))}>
          📅 Mes réservations
        </Link>
        <Link to="/historique-reservations" style={linkStyle(isActive('/historique-reservations'))}>
          🗂️ Historique
        </Link>
        <Link to="/profile" style={linkStyle(isActive('/profile'))}>
          Mon profil
        </Link>
      </div>

      {/* Utilisateur + déconnexion */}
      <div className="navbar-actions">
        <div className="navbar-user">
          <div className="avatar">{initials}</div>
          <div style={{ display: 'flex', flexDirection: 'column', lineHeight: 1.3 }}>
            <span style={{ fontWeight: 600, color: 'var(--gray-800)', fontSize: 14 }}>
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
          style={{ width: 'auto', padding: '8px 16px', fontSize: 14 }}
        >
          Déconnexion
        </button>
      </div>
    </nav>
  )
}
