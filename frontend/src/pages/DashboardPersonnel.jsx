import { useState, useEffect } from 'react'
import { useNavigate, Link } from 'react-router-dom'
import Navbar from '../components/Navbar'
import { userAPI, roomAPI } from '../services/api'

export default function DashboardPersonnel() {
  const navigate = useNavigate()
  const [profile,  setProfile]  = useState(null)
  const [stats,    setStats]    = useState({ total: 0, disponible: 0, maintenance: 0, desactivee: 0 })
  const [loading,  setLoading]  = useState(true)

  useEffect(() => { init() }, [])

  const init = async () => {
    try {
      const res = await userAPI.getProfile()
      if (res.data.role !== 'PERSONNEL') {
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

  if (loading) return (
    <div style={{ minHeight: '100vh', background: '#f0f4f8' }}>
      <Navbar />
      <div style={{ textAlign: 'center', padding: '80px 0' }}>
        <div className="spinner" style={{ borderTopColor: 'var(--primary)', borderColor: 'var(--gray-200)', width: 36, height: 36 }} />
        <p style={{ marginTop: 16, color: 'var(--gray-400)' }}>Chargement de votre espace…</p>
      </div>
    </div>
  )

  const STAT_CARDS = [
    { icon: '🚪', label: 'Total salles',     value: stats.total,       color: '#dbeafe', text: '#1e40af' },
    { icon: '✅', label: 'Disponibles',       value: stats.disponible,  color: '#d1fae5', text: '#065f46' },
    { icon: '🔧', label: 'En maintenance',    value: stats.maintenance, color: '#fef3c7', text: '#92400e' },
    { icon: '🔒', label: 'Désactivées',       value: stats.desactivee,  color: '#f3f4f6', text: '#374151' },
  ]

  const ACTIONS = [
    {
      icon: '🚪',
      title: 'Catalogue des salles',
      desc:  'Consulter, rechercher et filtrer toutes les salles',
      path:  '/rooms',
      primary: true,
    },
    {
      icon: '➕',
      title: 'Ajouter une salle',
      desc:  'Créer une nouvelle salle dans le catalogue',
      path:  '/rooms/new',
      primary: false,
    },
    {
      icon: '🏢',
      title: 'Gérer les bâtiments',
      desc:  'Créer et modifier les bâtiments du campus',
      path:  '/buildings',
      primary: false,
    },
    {
      icon: '🖥️',
      title: 'Gérer les équipements',
      desc:  'Ajouter, modifier et supprimer les équipements des salles',
      path:  '/equipements',
      primary: false,
    },
    {
      icon: '📥',
      title: 'Exporter le catalogue',
      desc:  'Télécharger toutes les salles en fichier CSV',
      path:  '/rooms',
      primary: false,
      csv: true,
    },
  ]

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

  return (
    <div style={{ minHeight: '100vh', background: '#f0f4f8' }}>
      <Navbar />

      <main className="dashboard" style={{ maxWidth: 960 }}>

        {/* Bannière */}
        <div style={{
          background: 'linear-gradient(135deg, #065f46 0%, #059669 100%)',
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
              Espace Personnel
            </div>
            <h1 style={{ fontSize: 24, fontWeight: 800, margin: 0 }}>
              Tableau de bord 🏢
            </h1>
            <p style={{ opacity: 0.85, marginTop: 6, fontSize: 15 }}>
              Bonjour, <strong>{profile?.firstName} {profile?.lastName}</strong> — gestion des salles et bâtiments
            </p>
          </div>
          <span className="badge badge-personnel" style={{ fontSize: 13, padding: '6px 16px' }}>
            PERSONNEL
          </span>
        </div>

        {/* Statistiques */}
        <div style={{
          display: 'grid',
          gridTemplateColumns: 'repeat(auto-fit, minmax(180px, 1fr))',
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
              a.csv ? (
                <button
                  key={i}
                  onClick={handleExport}
                  style={{
                    background: '#f0fdf4',
                    border: '1.5px solid #bbf7d0',
                    borderRadius: 12,
                    padding: '20px 16px',
                    cursor: 'pointer',
                    textAlign: 'left',
                    transition: 'transform 0.15s, box-shadow 0.15s',
                  }}
                  onMouseOver={e => { e.currentTarget.style.transform = 'translateY(-3px)'; e.currentTarget.style.boxShadow = 'var(--shadow-lg)' }}
                  onMouseOut={e =>  { e.currentTarget.style.transform = 'translateY(0)';    e.currentTarget.style.boxShadow = 'none' }}
                >
                  <div style={{ fontSize: 28, marginBottom: 8 }}>{a.icon}</div>
                  <div style={{ fontWeight: 600, fontSize: 14, color: 'var(--gray-800)', marginBottom: 4 }}>{a.title}</div>
                  <div style={{ fontSize: 12, color: 'var(--gray-600)' }}>{a.desc}</div>
                </button>
              ) : (
                <Link key={i} to={a.path} style={{ textDecoration: 'none' }}>
                  <div
                    style={{
                      background: a.primary
                        ? 'linear-gradient(135deg, #2563eb, #7c3aed)'
                        : a.equipments ? '#f0f9ff' : '#f8faff',
                      border: a.primary ? 'none' : a.equipments ? '1.5px solid #bae6fd' : '1.5px solid var(--gray-200)',
                      borderRadius: 12,
                      padding: '20px 16px',
                      cursor: 'pointer',
                      height: '100%',
                      transition: 'transform 0.15s, box-shadow 0.15s',
                    }}
                    onMouseOver={e => { e.currentTarget.style.transform = 'translateY(-3px)'; e.currentTarget.style.boxShadow = 'var(--shadow-lg)' }}
                    onMouseOut={e =>  { e.currentTarget.style.transform = 'translateY(0)';    e.currentTarget.style.boxShadow = 'none' }}
                  >
                    <div style={{ fontSize: 28, marginBottom: 8 }}>{a.icon}</div>
                    <div style={{ fontWeight: 600, fontSize: 14, color: a.primary ? 'white' : 'var(--gray-800)', marginBottom: 4 }}>{a.title}</div>
                    <div style={{ fontSize: 12, color: a.primary ? 'rgba(255,255,255,0.8)' : 'var(--gray-600)' }}>{a.desc}</div>
                  </div>
                </Link>
              )
            ))}
          </div>
        </div>

        {/* Accès rapide profil */}
        <div className="profile-card">
          <h2>👤 Mon compte</h2>
          <div style={{ display: 'flex', alignItems: 'center', gap: 20 }}>
            <div style={{
              width: 56, height: 56, borderRadius: '50%',
              background: 'linear-gradient(135deg, #065f46, #059669)',
              display: 'flex', alignItems: 'center', justifyContent: 'center',
              color: 'white', fontWeight: 700, fontSize: 20,
            }}>
              {profile?.firstName?.[0]}{profile?.lastName?.[0]}
            </div>
            <div>
              <p style={{ fontWeight: 600, fontSize: 16 }}>{profile?.firstName} {profile?.lastName}</p>
              <p style={{ fontSize: 13, color: 'var(--gray-400)' }}>{profile?.email}</p>
              <span className="badge badge-personnel" style={{ marginTop: 4 }}>PERSONNEL</span>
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

