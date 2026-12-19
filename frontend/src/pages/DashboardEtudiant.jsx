import { useState, useEffect } from 'react'
import { useNavigate } from 'react-router-dom'
import Navbar from '../components/Navbar'
import { userAPI } from '../services/api'

// Services réellement disponibles dans SmartCampus pour un étudiant
const SERVICES = [
  { icon: '🚪', title: 'Salles du campus',     desc: 'Rechercher une salle disponible',          color: 'rgba(56,189,248,.16)',  path: '/rooms' },
  { icon: '🗓️', title: 'Mes réservations',    desc: 'Suivre et gérer vos demandes',             color: 'rgba(167,139,250,.16)', path: '/mes-reservations' },
  { icon: '🕘', title: 'Historique',           desc: 'Vos réservations passées',                 color: 'rgba(74,222,128,.16)',  path: '/historique-reservations' },
  { icon: '🛠️', title: 'Mes signalements',    desc: 'Signaler un problème et suivre son état',  color: 'rgba(251,191,36,.16)',  path: '/mes-signalements' },
  { icon: '🔔', title: 'Notifications',        desc: 'Décisions et rappels de réservation',      color: 'rgba(56,189,248,.16)',  path: '/notifications' },
  { icon: '🏢', title: 'Bâtiments',            desc: 'Explorer les bâtiments du campus',         color: 'rgba(167,139,250,.16)', path: '/buildings' },
  { icon: '👤', title: 'Mon profil',           desc: 'Informations et mot de passe',             color: 'rgba(74,222,128,.16)',  path: '/profile' },
]

export default function DashboardEtudiant() {
  const navigate = useNavigate()
  const [profile, setProfile]  = useState(null)
  const [loading, setLoading]  = useState(true)

  useEffect(() => {
    init()
  }, [])

  const init = async () => {
    try {
      const res = await userAPI.getProfile()
      setProfile(res.data)
      // Vérification côté client : si pas ETUDIANT → redirect
      if (res.data.role !== 'ETUDIANT') {
        navigate('/dashboard', { replace: true })
        return
      }
    } catch {
      navigate('/login', { replace: true })
    } finally {
      setLoading(false)
    }
  }

  if (loading) {
    return (
      <div style={{ minHeight: '100vh', background: 'rgba(56,189,248,.16)' }}>
        <Navbar />
        <div style={{ textAlign: 'center', padding: '80px 0', color: 'var(--gray-400)' }}>
          <div className="spinner" style={{ borderTopColor: 'var(--primary)', borderColor: 'var(--gray-200)', width: 36, height: 36 }} />
          <p style={{ marginTop: 16 }}>Chargement de votre espace étudiant...</p>
        </div>
      </div>
    )
  }

  return (
    <div style={{ minHeight: '100vh', background: 'rgba(56,189,248,.16)' }}>
      <Navbar />

      <main className="dashboard">

        {/* Bannière étudiant */}
        <div style={{
          background: 'linear-gradient(135deg, rgba(56,189,248,.26) 0%, rgba(167,139,250,.14) 100%)',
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
            <div style={{ fontSize: 13, opacity: 0.8, marginBottom: 4, textTransform: 'uppercase', letterSpacing: 1 }}>
              Espace Étudiant
            </div>
            <h1 style={{ fontSize: 26, fontWeight: 800, margin: 0 }}>
              Mon tableau de bord 🎓
            </h1>
            <p style={{ opacity: 0.85, marginTop: 6, fontSize: 15 }}>
              Bonjour, <strong>{profile?.firstName} {profile?.lastName}</strong> — bonne journée d'études !
            </p>
          </div>
          <span className="badge badge-etudiant" style={{ fontSize: 14, padding: '6px 16px' }}>
            ÉTUDIANT
          </span>
        </div>

        {/* Services */}
        <div className="profile-card" style={{ marginBottom: 24 }}>
          <h2>🎓 Mes services</h2>
          <div style={{
            display: 'grid',
            gridTemplateColumns: 'repeat(auto-fit, minmax(180px, 1fr))',
            gap: 14,
          }}>
            {SERVICES.map((s, i) => (
              <div
                key={i}
                style={{
                  background: s.color,
                  borderRadius: 12,
                  padding: '18px 16px',
                  cursor: 'pointer',
                  border: '1px solid rgba(0,0,0,0.05)',
                  transition: 'transform 0.15s, box-shadow 0.15s',
                }}
                onClick={() => navigate(s.path)}
                onMouseOver={e => {
                  e.currentTarget.style.transform = 'translateY(-3px)'
                  e.currentTarget.style.boxShadow = 'var(--shadow-lg)'
                }}
                onMouseOut={e => {
                  e.currentTarget.style.transform = 'translateY(0)'
                  e.currentTarget.style.boxShadow = 'none'
                }}
              >
                <div style={{ fontSize: 28, marginBottom: 8 }}>{s.icon}</div>
                <div style={{ fontWeight: 600, fontSize: 14, color: 'var(--gray-800)', marginBottom: 4 }}>
                  {s.title}
                </div>
                <div style={{ fontSize: 12, color: 'var(--gray-600)' }}>{s.desc}</div>
              </div>
            ))}
          </div>
        </div>

      </main>
    </div>
  )
}
