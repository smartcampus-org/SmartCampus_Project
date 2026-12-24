import { useState, useEffect, useCallback } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import Navbar from '../components/Navbar'
import { roomAPI, buildingAPI } from '../services/api'

const STATUS_LABELS = {
  DISPONIBLE:     { label: 'Disponible',    color: 'rgba(74,222,128,.16)', text: '#86EFAC' },
  OCCUPEE:        { label: 'Occupée',       color: 'rgba(251,191,36,.16)', text: '#FCD34D' },
  EN_MAINTENANCE: { label: 'Maintenance',   color: 'rgba(248,113,113,.16)', text: '#FCA5A5' },
  DESACTIVEE:     { label: 'Désactivée',    color: 'rgba(255,255,255,.06)', text: '#AAB5C8' },
}

const TYPE_LABELS = {
  AMPHITHEATRE:  'Amphithéâtre',
  SALLE_TP:      'Salle TP',
  SALLE_COURS:   'Salle de cours',
  LABORATOIRE:   'Laboratoire',
  SALLE_REUNION: 'Salle de réunion',
  BUREAU:        'Bureau',
  AUTRE:         'Autre',
}

export default function Rooms() {
  const navigate = useNavigate()
  const user = (() => { try { return JSON.parse(localStorage.getItem('user')) } catch { return null } })()
  // D7 — seul le Personnel gère le catalogue
  const isAdmin = user?.role === 'PERSONNEL'

  const [rooms,     setRooms]     = useState([])
  const [buildings, setBuildings] = useState([])
  const [loading,   setLoading]   = useState(true)
  const [error,     setError]     = useState('')
  const [page,      setPage]      = useState(0)
  const [totalPages, setTotalPages] = useState(0)
  const [totalElements, setTotalElements] = useState(0)
  const [deleteMsg, setDeleteMsg] = useState('')

  // Filtre bâtiment transmis par l'URL (ex. /rooms?buildingId=3 depuis la page Bâtiments)
  const [searchParams, setSearchParams] = useSearchParams()
  const urlBuildingId = searchParams.get('buildingId') || ''

  const [filters, setFilters] = useState({
    keyword: '', status: '', type: '', buildingId: urlBuildingId, minCapacity: ''
  })
  const [applied, setApplied] = useState(urlBuildingId ? { buildingId: urlBuildingId } : {})

  // Si l'URL change (navigation, retour arrière), on resynchronise le filtre bâtiment
  useEffect(() => {
    setFilters(f => (f.buildingId === urlBuildingId ? f : { ...f, buildingId: urlBuildingId }))
    setApplied(a => ((a.buildingId || '') === urlBuildingId ? a : { ...a, buildingId: urlBuildingId }))
    setPage(0)
  }, [urlBuildingId])

  const activeBuilding = applied.buildingId
    ? buildings.find(b => String(b.id) === String(applied.buildingId))
    : null

  useEffect(() => {
    buildingAPI.findAll()
      .then(r => setBuildings(r.data))
      .catch(() => {})
  }, [])

  const fetchRooms = useCallback(async (currentFilters, currentPage) => {
    setLoading(true)
    setError('')
    try {
      const params = { page: currentPage, size: 9 }
      const hasFilter = Object.values(currentFilters).some(v => v !== '')
      if (hasFilter) {
        if (currentFilters.keyword)    params.keyword     = currentFilters.keyword
        if (currentFilters.status)     params.status      = currentFilters.status
        if (currentFilters.type)       params.type        = currentFilters.type
        if (currentFilters.buildingId) params.buildingId  = currentFilters.buildingId
        if (currentFilters.minCapacity) params.minCapacity = currentFilters.minCapacity
        const r = await roomAPI.search(params)
        setRooms(r.data.content)
        setTotalPages(r.data.totalPages)
        setTotalElements(r.data.totalElements)
      } else {
        const r = await roomAPI.findAll(params)
        setRooms(r.data.content)
        setTotalPages(r.data.totalPages)
        setTotalElements(r.data.totalElements)
      }
    } catch {
      setError('Impossible de charger les salles.')
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    fetchRooms(applied, page)
  }, [applied, page, fetchRooms])

  const handleSearch = e => {
    e.preventDefault()
    setPage(0)
    setApplied({ ...filters })
    setSearchParams(filters.buildingId ? { buildingId: filters.buildingId } : {})
  }

  const handleReset = () => {
    setFilters({ keyword: '', status: '', type: '', buildingId: '', minCapacity: '' })
    setApplied({})
    setPage(0)
    setSearchParams({})
  }

  const clearBuildingFilter = () => {
    setFilters(f => ({ ...f, buildingId: '' }))
    setApplied(a => ({ ...a, buildingId: '' }))
    setPage(0)
    setSearchParams({})
  }

  const handleDelete = async (id, name) => {
    if (!window.confirm(`Supprimer la salle « ${name} » ?`)) return
    try {
      await roomAPI.remove(id)
      setDeleteMsg('Salle supprimée avec succès.')
      fetchRooms(applied, page)
      setTimeout(() => setDeleteMsg(''), 3000)
    } catch (err) {
      setDeleteMsg('Erreur : ' + (err.response?.data?.message || 'suppression impossible'))
      setTimeout(() => setDeleteMsg(''), 4000)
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
      alert('Erreur lors de l\'export.')
    }
  }

  return (
    <div style={{ minHeight: '100vh', background: 'rgba(56,189,248,.16)' }}>
      <Navbar />

      <main className="dashboard" style={{ maxWidth: 1100 }}>

        {/* En-tête */}
        <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: 24, flexWrap: 'wrap', gap: 12 }}>
          <div>
            <h1 style={{ fontSize: 26, fontWeight: 700, color: 'var(--gray-800)' }}>🚪 Catalogue des salles</h1>
            <p style={{ color: 'var(--gray-400)', fontSize: 14, marginTop: 4 }}>
              {totalElements} salle{totalElements !== 1 ? 's' : ''} trouvée{totalElements !== 1 ? 's' : ''}
            </p>
          </div>
          <div style={{ display: 'flex', gap: 10 }}>
            <button onClick={handleExport} className="btn btn-outline" style={{ width: 'auto', padding: '9px 18px', fontSize: 14 }}>
              📥 Export CSV
            </button>
            {isAdmin && (
              <button onClick={() => navigate('/rooms/new')} className="btn btn-primary" style={{ width: 'auto', padding: '9px 18px', fontSize: 14 }}>
                + Nouvelle salle
              </button>
            )}
          </div>
        </div>

        {deleteMsg && (
          <div className={`alert ${deleteMsg.startsWith('Erreur') ? 'alert-error' : 'alert-success'}`} style={{ marginBottom: 16 }}>
            {deleteMsg}
          </div>
        )}

        {/* Filtres */}
        <div className="profile-card" style={{ padding: '20px 24px', marginBottom: 20 }}>
          <form onSubmit={handleSearch}>
            <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(160px, 1fr))', gap: 12, marginBottom: 12 }}>
              <div className="form-group" style={{ marginBottom: 0 }}>
                <label>Recherche libre</label>
                <input
                  placeholder="Numéro, nom, bâtiment..."
                  value={filters.keyword}
                  onChange={e => setFilters({ ...filters, keyword: e.target.value })}
                />
              </div>
              <div className="form-group" style={{ marginBottom: 0 }}>
                <label>Statut</label>
                <select value={filters.status} onChange={e => setFilters({ ...filters, status: e.target.value })}>
                  <option value="">Tous</option>
                  {Object.entries(STATUS_LABELS).map(([k, v]) => (
                    <option key={k} value={k}>{v.label}</option>
                  ))}
                </select>
              </div>
              <div className="form-group" style={{ marginBottom: 0 }}>
                <label>Type</label>
                <select value={filters.type} onChange={e => setFilters({ ...filters, type: e.target.value })}>
                  <option value="">Tous</option>
                  {Object.entries(TYPE_LABELS).map(([k, v]) => (
                    <option key={k} value={k}>{v}</option>
                  ))}
                </select>
              </div>
              <div className="form-group" style={{ marginBottom: 0 }}>
                <label>Bâtiment</label>
                <select value={filters.buildingId} onChange={e => setFilters({ ...filters, buildingId: e.target.value })}>
                  <option value="">Tous</option>
                  {buildings.map(b => (
                    <option key={b.id} value={b.id}>{b.name}</option>
                  ))}
                </select>
              </div>
              <div className="form-group" style={{ marginBottom: 0 }}>
                <label>Capacité min.</label>
                <input
                  type="number" min="1" placeholder="ex: 30"
                  value={filters.minCapacity}
                  onChange={e => setFilters({ ...filters, minCapacity: e.target.value })}
                />
              </div>
            </div>
            <div style={{ display: 'flex', gap: 8 }}>
              <button type="submit" className="btn btn-primary" style={{ width: 'auto', padding: '9px 20px', fontSize: 14 }}>
                🔍 Rechercher
              </button>
              <button type="button" onClick={handleReset} className="btn btn-outline" style={{ width: 'auto', padding: '9px 20px', fontSize: 14 }}>
                Réinitialiser
              </button>
            </div>
          </form>
        </div>

        {/* Filtre bâtiment actif */}
        {applied.buildingId && (
          <div className="alert alert-success" style={{ marginBottom: 16, display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 12, flexWrap: 'wrap' }}>
            <span>
              🏢 Salles du bâtiment <strong>{activeBuilding ? activeBuilding.name : `#${applied.buildingId}`}</strong>
            </span>
            <button
              type="button"
              onClick={clearBuildingFilter}
              className="btn btn-outline"
              style={{ width: 'auto', padding: '6px 14px', fontSize: 13 }}
            >
              ✕ Afficher toutes les salles
            </button>
          </div>
        )}

        {/* Liste */}
        {error && <div className="alert alert-error">{error}</div>}

        {loading ? (
          <div style={{ textAlign: 'center', padding: 60 }}>
            <div className="spinner" style={{ borderTopColor: 'var(--primary)', borderColor: 'var(--gray-200)', width: 36, height: 36 }} />
          </div>
        ) : rooms.length === 0 ? (
          <div className="profile-card" style={{ textAlign: 'center', padding: 48, color: 'var(--gray-400)' }}>
            <div style={{ fontSize: 48, marginBottom: 12 }}>🔍</div>
            <p>Aucune salle ne correspond à vos critères.</p>
          </div>
        ) : (
          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(300px, 1fr))', gap: 16, marginBottom: 24 }}>
            {rooms.map(room => {
              const st = STATUS_LABELS[room.status] || { label: room.status, color: 'rgba(255,255,255,.06)', text: '#7DD3FC' }
              return (
                <div key={room.id} className="profile-card" style={{ padding: 20, marginBottom: 0, display: 'flex', flexDirection: 'column', gap: 10 }}>
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start' }}>
                    <div>
                      <h3 style={{ fontSize: 16, fontWeight: 700, color: 'var(--gray-800)' }}>
                        {room.roomNumber} {room.name && `— ${room.name}`}
                      </h3>
                      <p style={{ fontSize: 13, color: 'var(--gray-400)', marginTop: 2 }}>
                        🏢 {room.buildingName} · Étage {room.floor}
                      </p>
                    </div>
                    <span style={{ background: st.color, color: st.text, padding: '3px 10px', borderRadius: 20, fontSize: 12, fontWeight: 600, whiteSpace: 'nowrap' }}>
                      {st.label}
                    </span>
                  </div>

                  <div style={{ display: 'flex', gap: 16, fontSize: 13, color: 'var(--gray-600)' }}>
                    <span>👥 {room.capacity} places</span>
                    <span>🏷️ {TYPE_LABELS[room.type] || room.type}</span>
                    <span>🖥️ {room.equipmentCount} équip.</span>
                  </div>

                  <div style={{ display: 'flex', gap: 8, marginTop: 4 }}>
                    <Link to={`/rooms/${room.id}`} style={{ flex: 1 }}>
                      <button className="btn btn-outline" style={{ width: '100%', padding: '7px 12px', fontSize: 13 }}>
                        Voir le détail
                      </button>
                    </Link>
                    {isAdmin && (
                      <>
                        <Link to={`/rooms/${room.id}/edit`} style={{ flex: 1 }}>
                          <button className="btn btn-outline" style={{ width: '100%', padding: '7px 12px', fontSize: 13 }}>
                            ✏️ Modifier
                          </button>
                        </Link>
                        <button
                          onClick={() => handleDelete(room.id, room.roomNumber)}
                          className="btn btn-danger"
                          style={{ padding: '7px 12px', fontSize: 13, width: 'auto' }}
                        >
                          🗑️
                        </button>
                      </>
                    )}
                  </div>
                </div>
              )
            })}
          </div>
        )}

        {/* Pagination */}
        {totalPages > 1 && (
          <div style={{ display: 'flex', justifyContent: 'center', gap: 8, marginBottom: 32 }}>
            <button
              className="btn btn-outline"
              style={{ width: 'auto', padding: '8px 16px', fontSize: 14 }}
              disabled={page === 0}
              onClick={() => setPage(p => p - 1)}
            >
              ← Précédent
            </button>
            <span style={{ padding: '8px 16px', fontSize: 14, color: 'var(--gray-600)', alignSelf: 'center' }}>
              Page {page + 1} / {totalPages}
            </span>
            <button
              className="btn btn-outline"
              style={{ width: 'auto', padding: '8px 16px', fontSize: 14 }}
              disabled={page >= totalPages - 1}
              onClick={() => setPage(p => p + 1)}
            >
              Suivant →
            </button>
          </div>
        )}
      </main>
    </div>
  )
}

