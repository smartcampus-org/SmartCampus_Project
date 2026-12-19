import { useState, useEffect } from 'react'
import { useNavigate, Link } from 'react-router-dom'
import Navbar from '../components/Navbar'
import { userAPI, roomAPI } from '../services/api'

export default function DashboardProfesseur() {
  const navigate = useNavigate()
  const [profile, setProfile] = useState(null)
  const [rooms,   setRooms]   = useState([])
  const [loading, setLoading] = useState(true)

  useEffect(() => { init() }, [])

  const init = async () => {
    try {
      const res = await userAPI.getProfile()
      if (res.data.role !== 'PROFESSEUR') {
        navigate('/dashboard', { replace: true })
        return
      }
      setProfile(res.data)
      // Charge les salles disponibles pour l'affichage rapide
      const r = await roomAPI.search({ status: 'DISPONIBLE', page: 0, size: 6 })
      setRooms(r.data.content)
    } catch {
      navigate('/login', { replace: true })
    } finally {
      setLoading(false)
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

  if (loading) return (
    <div style={{ minHeight: '100vh', background: 'rgba(56,189,248,.16)' }}>
      <Navbar />
      <div style={{ textAlign: 'center', padding: '80px 0' }}>
        <div className="spinner" style={{ borderTopColor: 'var(--primary)', borderColor: 'var(--gray-200)', width: 36, height: 36 }} />
        <p style={{ marginTop: 16, color: 'var(--gray-400)' }}>Chargement de votre espace…</p>
      </div>
    </div>
  )

  const TYPE_ICONS = {
    AMPHITHEATRE:  '🎭',
    SALLE_TP:      '🔬',
    SALLE_COURS:   '📖',
    LABORATOIRE:   '🧪',
    SALLE_REUNION: '🤝',
    BUREAU:        '💼',
    AUTRE:         '🚪',
  }

  const SERVICES = [
    { icon: '🚪', title: 'Catalogue des salles',  desc: 'Consulter et rechercher toutes les salles', path: '/rooms' },
    { icon: '🏢', title: 'Bâtiments du campus',   desc: 'Explorer les bâtiments disponibles',       path: '/buildings' },
    { icon: '📥', title: 'Export CSV',             desc: 'Télécharger la liste des salles',          csv: true },
    { icon: '👤', title: 'Mon profil',             desc: 'Consulter et modifier mes informations',   path: '/profile' },
  ]

  return (
    <div style={{ minHeight: '100vh', background: 'rgba(56,189,248,.16)' }}>
      <Navbar />

      <main className="dashboard" style={{ maxWidth: 960 }}>

        {/* Bannière */}
        <div style={{
          background: 'linear-gradient(135deg, rgba(167,139,250,.26) 0%, rgba(167,139,250,.14) 100%)',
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
              Espace Professeur
            </div>
            <h1 style={{ fontSize: 24, fontWeight: 800, margin: 0 }}>
              Tableau de bord 👨‍🏫
            </h1>
            <p style={{ opacity: 0.85, marginTop: 6, fontSize: 15 }}>
              Bonjour, <strong>{profile?.firstName} {profile?.lastName}</strong>
            </p>
          </div>
          <span className="badge badge-professeur" style={{ fontSize: 13, padding: '6px 16px' }}>
            PROFESSEUR
          </span>
        </div>

        {/* Services */}
        <div className="profile-card" style={{ marginBottom: 24 }}>
          <h2>🎓 Mes services</h2>
          <div style={{
            display: 'grid',
            gridTemplateColumns: 'repeat(auto-fit, minmax(200px, 1fr))',
            gap: 14,
          }}>
            {SERVICES.map((s, i) => (
              s.csv ? (
                <button
                  key={i}
                  onClick={handleExport}
                  style={{
                    background: 'rgba(167,139,250,.16)',
                    border: '1.5px solid rgba(167,139,250,.35)',
                    borderRadius: 12,
                    padding: '20px 16px',
                    cursor: 'pointer',
                    textAlign: 'left',
                    transition: 'transform 0.15s, box-shadow 0.15s',
                  }}
                  onMouseOver={e => { e.currentTarget.style.transform = 'translateY(-3px)'; e.currentTarget.style.boxShadow = 'var(--shadow-lg)' }}
                  onMouseOut={e =>  { e.currentTarget.style.transform = 'translateY(0)';    e.currentTarget.style.boxShadow = 'none' }}
                >
                  <div style={{ fontSize: 28, marginBottom: 8 }}>{s.icon}</div>
                  <div style={{ fontWeight: 600, fontSize: 14, color: 'var(--gray-800)', marginBottom: 4 }}>{s.title}</div>
                  <div style={{ fontSize: 12, color: 'var(--gray-600)' }}>{s.desc}</div>
                </button>
              ) : (
                <Link key={i} to={s.path} style={{ textDecoration: 'none' }}>
                  <div
                    style={{
                      background: 'rgba(167,139,250,.16)',
                      border: '1.5px solid rgba(167,139,250,.35)',
                      borderRadius: 12,
                      padding: '20px 16px',
                      cursor: 'pointer',
                      transition: 'transform 0.15s, box-shadow 0.15s',
                    }}
                    onMouseOver={e => { e.currentTarget.style.transform = 'translateY(-3px)'; e.currentTarget.style.boxShadow = 'var(--shadow-lg)' }}
                    onMouseOut={e =>  { e.currentTarget.style.transform = 'translateY(0)';    e.currentTarget.style.boxShadow = 'none' }}
                  >
                    <div style={{ fontSize: 28, marginBottom: 8 }}>{s.icon}</div>
                    <div style={{ fontWeight: 600, fontSize: 14, color: 'var(--gray-800)', marginBottom: 4 }}>{s.title}</div>
                    <div style={{ fontSize: 12, color: 'var(--gray-600)' }}>{s.desc}</div>
                  </div>
                </Link>
              )
            ))}
          </div>
        </div>

        {/* Salles disponibles */}
        <div className="profile-card" style={{ marginBottom: 24 }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 16, borderBottom: '1px solid var(--gray-200)', paddingBottom: 12 }}>
            <h2 style={{ margin: 0, border: 'none', padding: 0 }}>✅ Salles disponibles</h2>
            <Link to="/rooms" style={{ fontSize: 13, color: 'var(--primary)', textDecoration: 'none', fontWeight: 500 }}>
              Voir toutes →
            </Link>
          </div>
          {rooms.length === 0 ? (
            <p style={{ color: 'var(--gray-400)', fontSize: 14 }}>Aucune salle disponible en ce moment.</p>
          ) : (
            <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(250px, 1fr))', gap: 12 }}>
              {rooms.map(room => (
                <Link key={room.id} to={`/rooms/${room.id}`} style={{ textDecoration: 'none' }}>
                  <div style={{
                    padding: '14px 16px',
                    background: 'rgba(74,222,128,.16)',
                    border: '1px solid rgba(74,222,128,.35)',
                    borderRadius: 10,
                    cursor: 'pointer',
                    transition: 'transform 0.15s',
                  }}
                  onMouseOver={e => e.currentTarget.style.transform = 'translateY(-2px)'}
                  onMouseOut={e =>  e.currentTarget.style.transform = 'translateY(0)'}
                  >
                    <div style={{ display: 'flex', alignItems: 'center', gap: 8, marginBottom: 6 }}>
                      <span style={{ fontSize: 20 }}>{TYPE_ICONS[room.type] || '🚪'}</span>
                      <span style={{ fontWeight: 700, fontSize: 14, color: 'var(--gray-800)' }}>
                        {room.roomNumber}
                      </span>
                    </div>
                    <p style={{ fontSize: 12, color: 'var(--gray-600)', margin: 0 }}>
                      🏢 {room.buildingName} · 👥 {room.capacity} places
                    </p>
                  </div>
                </Link>
              ))}
            </div>
          )}
        </div>

        {/* Mon compte */}
        <div className="profile-card">
          <h2>👤 Mon compte</h2>
          <div style={{ display: 'flex', alignItems: 'center', gap: 20 }}>
            <div style={{
              width: 56, height: 56, borderRadius: '50%',
              background: 'linear-gradient(135deg, rgba(167,139,250,.26) 0%, rgba(167,139,250,.14) 100%)',
              display: 'flex', alignItems: 'center', justifyContent: 'center',
              color: 'white', fontWeight: 700, fontSize: 20,
            }}>
              {profile?.firstName?.[0]}{profile?.lastName?.[0]}
            </div>
            <div>
              <p style={{ fontWeight: 600, fontSize: 16 }}>{profile?.firstName} {profile?.lastName}</p>
              <p style={{ fontSize: 13, color: 'var(--gray-400)' }}>{profile?.email}</p>
              <span className="badge badge-professeur" style={{ marginTop: 4 }}>PROFESSEUR</span>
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
