import { useState, useEffect, useCallback } from 'react'
import { Link } from 'react-router-dom'
import Navbar from '../components/Navbar'
import Pagination from '../components/Pagination'
import { reportAPI } from '../services/api'
import { REPORT_CATEGORIES, REPORT_STATUS, Pill, formatDateTime } from '../utils/labels'

/**
 * Sprint 4 — SIGNAL — Suivi de mes signalements (Étudiant, Professeur).
 * Un nouveau signalement se fait depuis la fiche d'une salle (bouton « Signaler un problème »).
 */
const PAGE_SIZE = 20

export default function MesSignalements() {
  const [items,      setItems]      = useState([])
  const [page,       setPage]       = useState(0)
  const [totalPages, setTotalPages] = useState(0)
  const [totalItems, setTotalItems] = useState(0)
  const [loading,    setLoading]    = useState(true)
  const [error,      setError]      = useState(null)

  const load = useCallback(async () => {
    setLoading(true)
    try {
      const r = await reportAPI.getMine({ page, size: PAGE_SIZE })
      setItems(r.data.content)
      setTotalPages(r.data.totalPages)
      setTotalItems(r.data.totalElements)
    } catch (err) {
      if (err.response?.status !== 401) setError('Impossible de charger vos signalements.')
    } finally {
      setLoading(false)
    }
  }, [page])

  useEffect(() => { load() }, [load])

  return (
    <div style={{ minHeight: '100vh', background: 'rgba(56,189,248,.16)' }}>
      <Navbar />
      <main className="dashboard" style={{ maxWidth: 900 }}>
        <h1 style={{ fontSize: 24, fontWeight: 800, marginBottom: 6 }}>⚠️ Mes signalements</h1>
        <p style={{ color: 'var(--gray-500)', marginBottom: 20, fontSize: 14 }}>
          Pour signaler un problème, ouvrez la fiche de la salle depuis le <Link to="/rooms">catalogue</Link> et cliquez sur « Signaler un problème ».
        </p>

        {error && <div className="alert alert-error">{error}</div>}
        {loading && <div style={{ textAlign: 'center', padding: 40, color: 'var(--gray-400)' }}>Chargement…</div>}

        {!loading && !error && items.length === 0 && (
          <div className="profile-card" style={{ textAlign: 'center', padding: '48px 24px', color: 'var(--gray-500)' }}>
            Vous n'avez encore rien signalé.
          </div>
        )}

        <div style={{ display: 'flex', flexDirection: 'column', gap: 10, marginBottom: 20 }}>
          {!loading && items.map(r => {
            const st = REPORT_STATUS[r.status]
            return (
              <div key={r.id} className="profile-card" style={{ padding: '14px 18px' }}>
                <div style={{ display: 'flex', justifyContent: 'space-between', gap: 12, flexWrap: 'wrap' }}>
                  <div>
                    <strong>
                      <Link to={`/rooms/${r.roomId}`} style={{ color: 'var(--gray-800)', textDecoration: 'none' }}>
                        {r.roomNumber}{r.roomName ? ` — ${r.roomName}` : ''}
                      </Link>
                    </strong>
                    <span style={{ marginLeft: 10, fontSize: 13, color: 'var(--gray-600)' }}>{REPORT_CATEGORIES[r.category] || r.category}</span>
                    {r.equipmentName && <span style={{ marginLeft: 6, fontSize: 13, color: 'var(--gray-600)' }}>· 🔌 {r.equipmentName}</span>}
                  </div>
                  <Pill bg={st.bg} color={st.color}>{st.label}</Pill>
                </div>
                <p style={{ fontSize: 14, color: 'var(--gray-700)', marginTop: 8 }}>{r.description}</p>
                {r.staffComment && (
                  <div style={{ marginTop: 8, padding: '8px 12px', background: 'var(--gray-100)', borderRadius: 8, fontSize: 13 }}>
                    💬 <strong>Personnel :</strong> {r.staffComment}
                  </div>
                )}
                <div style={{ fontSize: 12, color: 'var(--gray-400)', marginTop: 8 }}>
                  Signalé le {formatDateTime(r.createdAt)}
                  {r.resolvedAt && ` · résolu le ${formatDateTime(r.resolvedAt)}`}
                </div>
              </div>
            )
          })}
        </div>

        {totalPages > 1 && (
          <Pagination page={page} totalPages={totalPages} totalItems={totalItems} pageSize={PAGE_SIZE} onPageChange={setPage} />
        )}
      </main>
    </div>
  )
}
