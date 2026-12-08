import { useState, useEffect } from 'react'
import { useNavigate, Link } from 'react-router-dom'
import Navbar from '../components/Navbar'
import { adminAPI, userAPI, roomAPI } from '../services/api'

const ACTIONS = [
  { icon: '🚪', title: 'Catalogue des salles',   desc: 'Consulter et gérer toutes les salles',          path: '/rooms',      color: '#dbeafe', primary: true  },
  { icon: '➕', title: 'Ajouter une salle',       desc: 'Créer une nouvelle salle dans le catalogue',     path: '/rooms/new',  color: '#d1fae5', primary: false },
  { icon: '🏢', title: 'Gérer les bâtiments',     desc: 'Créer et modifier les bâtiments du campus',      path: '/buildings',  color: '#ede9fe', primary: false },
  { icon: '🖥️', title: 'Gérer les équipements',  desc: 'Accéder aux équipements via la fiche d\'une salle', path: '/rooms',   color: '#f0f9ff', primary: false },
  { icon: '👤', title: 'Mon profil',              desc: 'Consulter et modifier mes informations',          path: '/profile',   color: '#fef3c7', primary: false },
  { icon: '📊', title: 'Statistiques',            desc: 'Taux d\'occupation et état du parc de salles',    path: '/rooms',     color: '#fce7f3', primary: false },
]

export default function DashboardAdmin() {
  const navigate  = useNavigate()
  const [profile, setProfile]   = useState(null)
  const [stats,   setStats]     = useState({ total: 0, disponible: 0, maintenance: 0, desactivee: 0 })
  const [apiMsg,  setApiMsg]    = useState('')
  const [loading, setLoading]   = useState(true)

  useEffect(() => { init() }, [])

  const init = async () => {
    try {
      const res = await userAPI.getProfile()
      // ADMIN uniquement — les autres rôles sont redirigés
      if (res.data.role !== 'ADMIN') {
        navigate('/dashboard', { replace: true })
        return
      }
      setProfile(res.data)
      await loadStats()
    } catch {
      navigate('/login', { replace: true })
    } finally {
      setLoading(false)
    }
  }

  const loadStats = async () => {
    try {
      const r = await roomAPI.getStats()
      setStats({
        total:       r.data.total,
        disponible:  r.data.disponible,
        maintenance: r.data.enMaintenance,
        desactivee:  r.data.desactivee,
      })
    } catch { /* stats non critiques */ }
  }

  const testAdminAccess = async () => {
    try {
      const res = await adminAPI.test()
      setApiMsg(`✅ ${res.data}`)
    } catch (err) {
      setApiMsg(`❌ ${err.response?.data?.message || 'Accès refusé par le serveur'}`)
    }
  }

  const handleExport = async () => {
    try {
      const r = await roomAPI.exportCsv()
      const url = window.URL.createObjectURL(new Blob([r.data]))
      const a = document.createElement('a')
      a.href = url
      a.download = 'smartcampus_rooms.csv'
      a.click()
      window.URL.revokeObjectURL(url)
    } catch {
      alert('Erreur lors de l\'export CSV.')
    }
  }

  if (loading) {
    return (
      <div style={{ minHeight: '100vh', background: '#f0f4f8' }}>
        <Navbar />
        <div style={{ textAlign: 'center', padding: '80px 0', color: 'var(--gray-400)' }}>
          <div className="spinner" style={{ borderTopColor: 'var(--primary)', borderColor: 'var(--gray-200)', width: 36, height: 36 }} />
          <p style={{ marginTop: 16 }}>Chargement de l'espace administrateur...</p>
        </div>
      </div>
    )
  }

  const STAT_CARDS = [
    { icon: '🚪', label: 'Total salles',    value: stats.total,       color: '#dbeafe', text: '#1e40af' },
    { icon: '✅', label: 'Disponibles',      value: stats.disponible,  color: '#d1fae5', text: '#065f46' },
    { icon: '🔧', label: 'En maintenance',   value: stats.maintenance, color: '#fef3c7', text: '#92400e' },
    { icon: '🔒', label: 'Désactivées',      value: stats.desactivee,  color: '#f3f4f6', text: '#374151' },
  ]

  return (
    <div style={{ minHeight: '100vh', background: '#f0f4f8' }}>
      <Navbar />

      <main className="dashboard" style={{ maxWidth: 960 }}>

        {/* Bannière admin */}
        <div style={{
          background: 'linear-gradient(135deg, #1e3a8a 0%, #7c3aed 100%)',
          borderRadius: 'var(--radius)',
          padding: '28px 32px',
          marginBottom: 28,
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'space-between',
          color: 'white',
          flexWrap: 'wrap',
          gap: 16,
        }}>
          <div>
            <div style={{ fontSize: 12, opacity: 0.8, marginBottom: 4, textTransform: 'uppercase', letterSpacing: 1 }}>
              Espace Administrateur
            </div>
            <h1 style={{ fontSize: 24, fontWeight: 800, margin: 0 }}>
              Tableau de bord Admin 🛡️
            </h1>
            <p style={{ opacity: 0.85, marginTop: 6, fontSize: 15 }}>
              Bonjour, <strong>{profile?.firstName} {profile?.lastName}</strong> — accès complet accordé
            </p>
          </div>
          <span className="badge badge-admin" style={{ fontSize: 14, padding: '6px 16px' }}>
            ADMINISTRATEUR
          </span>
        </div>

        {/* Statistiques temps réel */}
        <div style={{
          display: 'grid',
          gridTemplateColumns: 'repeat(auto-fit, minmax(160px, 1fr))',
          gap: 16,
          marginBottom: 24,
        }}>
          {STAT_CARDS.map((s, i) => (
            <div key={i} style={{
              background: s.color,
              borderRadius: 'var(--radius)',
              padding: '20px 24px',
              display: 'flex',
              flexDirection: 'column',
              gap: 6,
              boxShadow: 'var(--shadow)',
            }}>
              <span style={{ fontSize: 28 }}>{s.icon}</span>
              <span style={{ fontSize: 28, fontWeight: 800, color: s.text }}>{s.value}</span>
              <span style={{ fontSize: 13, color: s.text, fontWeight: 500 }}>{s.label}</span>
            </div>
          ))}
        </div>

        {/* Actions rapides */}
        <div className="profile-card" style={{ marginBottom: 24 }}>
          <h2>⚡ Actions rapides</h2>
          <div style={{
            display: 'grid',
            gridTemplateColumns: 'repeat(auto-fit, minmax(200px, 1fr))',
            gap: 14,
          }}>
            {ACTIONS.map((a, i) => (
              <Link key={i} to={a.path} style={{ textDecoration: 'none' }}>
                <div
                  style={{
                    background: a.primary
                      ? 'linear-gradient(135deg, #1e3a8a, #7c3aed)'
                      : a.color,
                    border: a.primary ? 'none' : '1px solid rgba(0,0,0,0.05)',
                    borderRadius: 12,
                    padding: '20px 16px',
                    cursor: 'pointer',
                    transition: 'transform 0.15s, box-shadow 0.15s',
                    height: '100%',
                  }}
                  onMouseOver={e => { e.currentTarget.style.transform = 'translateY(-3px)'; e.currentTarget.style.boxShadow = 'var(--shadow-lg)' }}
                  onMouseOut={e =>  { e.currentTarget.style.transform = 'translateY(0)';    e.currentTarget.style.boxShadow = 'none' }}
                >
                  <div style={{ fontSize: 28, marginBottom: 8 }}>{a.icon}</div>
                  <div style={{ fontWeight: 600, fontSize: 14, color: a.primary ? 'white' : 'var(--gray-800)', marginBottom: 4 }}>{a.title}</div>
                  <div style={{ fontSize: 12, color: a.primary ? 'rgba(255,255,255,0.8)' : 'var(--gray-600)' }}>{a.desc}</div>
                </div>
              </Link>
            ))}

            {/* Export CSV — bouton séparé car pas de route */}
            <button
              onClick={handleExport}
              style={{
                background: '#ecfdf5',
                border: '1px solid #bbf7d0',
                borderRadius: 12,
                padding: '20px 16px',
                cursor: 'pointer',
                textAlign: 'left',
                transition: 'transform 0.15s, box-shadow 0.15s',
              }}
              onMouseOver={e => { e.currentTarget.style.transform = 'translateY(-3px)'; e.currentTarget.style.boxShadow = 'var(--shadow-lg)' }}
              onMouseOut={e =>  { e.currentTarget.style.transform = 'translateY(0)';    e.currentTarget.style.boxShadow = 'none' }}
            >
              <div style={{ fontSize: 28, marginBottom: 8 }}>📥</div>
              <div style={{ fontWeight: 600, fontSize: 14, color: 'var(--gray-800)', marginBottom: 4 }}>Exporter CSV</div>
              <div style={{ fontSize: 12, color: 'var(--gray-600)' }}>Télécharger le catalogue des salles</div>
            </button>
          </div>
        </div>

        {/* Test d'accès API */}
        <div className="profile-card" style={{ marginBottom: 24 }}>
          <h2>🔐 Vérification d'accès API</h2>
          <p style={{ color: 'var(--gray-600)', fontSize: 14, marginBottom: 16 }}>
            Teste que le backend accepte bien votre token ADMIN (endpoint <code>/api/admin/test</code>).
          </p>
          <button
            className="btn btn-primary"
            style={{ width: 'auto', padding: '10px 24px' }}
            onClick={testAdminAccess}
          >
            🔐 Tester l'accès ADMIN
          </button>
          {apiMsg && (
            <div
              className={`alert ${apiMsg.startsWith('✅') ? 'alert-success' : 'alert-error'}`}
              style={{ marginTop: 16, marginBottom: 0 }}
            >
              {apiMsg}
            </div>
          )}
        </div>

        {/* Mon compte */}
        <div className="profile-card">
          <h2>👤 Mon compte</h2>
          <div style={{ display: 'flex', alignItems: 'center', gap: 20 }}>
            <div style={{
              width: 56, height: 56, borderRadius: '50%',
              background: 'linear-gradient(135deg, #1e3a8a, #7c3aed)',
              display: 'flex', alignItems: 'center', justifyContent: 'center',
              color: 'white', fontWeight: 700, fontSize: 20,
            }}>
              {profile?.firstName?.[0]}{profile?.lastName?.[0]}
            </div>
            <div>
              <p style={{ fontWeight: 600, fontSize: 16 }}>{profile?.firstName} {profile?.lastName}</p>
              <p style={{ fontSize: 13, color: 'var(--gray-400)' }}>{profile?.email}</p>
              <span className="badge badge-admin" style={{ marginTop: 4 }}>ADMIN</span>
            </div>
            <Link to="/profile" style={{ marginLeft: 'auto' }}>
              <button className="btn btn-outline" style={{ width: 'auto', padding: '9px 18px', fontSize: 14 }}>
                Modifier le profil
              </button>
            </Link>
          </div>
        </div>

      </main>
    </div>
  )
}
