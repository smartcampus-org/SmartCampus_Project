import { useState, useEffect, useCallback } from 'react'
import { useNavigate } from 'react-router-dom'
import Navbar from '../components/Navbar'
import Pagination from '../components/Pagination'
import { notificationAPI } from '../services/api'
import { formatDateTime } from '../utils/labels'

/**
 * Sprint 4 — NOTIF — Toutes mes notifications, de la plus récente à la plus ancienne.
 */
const PAGE_SIZE = 20

export default function Notifications() {
  const navigate = useNavigate()
  const [items,      setItems]      = useState([])
  const [page,       setPage]       = useState(0)
  const [totalPages, setTotalPages] = useState(0)
  const [totalItems, setTotalItems] = useState(0)
  const [unreadOnly, setUnreadOnly] = useState(false)
  const [loading,    setLoading]    = useState(true)
  const [error,      setError]      = useState(null)

  const load = useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      const r = await notificationAPI.getMine({ unreadOnly, page, size: PAGE_SIZE })
      setItems(r.data.content)
      setTotalPages(r.data.totalPages)
      setTotalItems(r.data.totalElements)
    } catch (err) {
      if (err.response?.status !== 401) setError('Impossible de charger les notifications.')
    } finally {
      setLoading(false)
    }
  }, [unreadOnly, page])

  useEffect(() => { load() }, [load])

  const open = async (n) => {
    if (!n.read) {
      try { await notificationAPI.markRead(n.id) } catch { /* ignore */ }
    }
    if (n.link) navigate(n.link)
    else load()
  }

  const markAll = async () => {
    try { await notificationAPI.markAllRead() } finally { load() }
  }

  return (
    <div style={{ minHeight: '100vh', background: 'rgba(56,189,248,.16)' }}>
      <Navbar />
      <main className="dashboard" style={{ maxWidth: 820 }}>
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 20, flexWrap: 'wrap', gap: 12 }}>
          <h1 style={{ fontSize: 24, fontWeight: 800 }}>🔔 Mes notifications</h1>
          <div style={{ display: 'flex', gap: 8, alignItems: 'center' }}>
            <label style={{ fontSize: 14, display: 'flex', gap: 6, alignItems: 'center', cursor: 'pointer' }}>
              <input type="checkbox" checked={unreadOnly} onChange={e => { setPage(0); setUnreadOnly(e.target.checked) }} />
              Non lues seulement
            </label>
            <button className="btn btn-outline" style={{ width: 'auto', padding: '8px 14px', fontSize: 13 }} onClick={markAll}>
              Tout marquer comme lu
            </button>
          </div>
        </div>

        {error && <div className="alert alert-error">{error}</div>}
        {loading && <div style={{ textAlign: 'center', padding: 40, color: 'var(--gray-400)' }}>Chargement…</div>}

        {!loading && !error && items.length === 0 && (
          <div className="profile-card" style={{ textAlign: 'center', padding: '48px 24px', color: 'var(--gray-500)' }}>
            Aucune notification{unreadOnly ? ' non lue' : ''}.
          </div>
        )}

        {!loading && items.length > 0 && (
          <div style={{ display: 'flex', flexDirection: 'column', gap: 8, marginBottom: 20 }}>
            {items.map(n => (
              <div key={n.id} className="profile-card" onClick={() => open(n)}
                   style={{ padding: '14px 18px', cursor: 'pointer', borderLeft: `4px solid ${n.read ? 'var(--gray-200)' : 'var(--primary)'}` }}>
                <div style={{ display: 'flex', justifyContent: 'space-between', gap: 12 }}>
                  <strong style={{ fontWeight: n.read ? 600 : 800 }}>{n.title}</strong>
                  <span style={{ fontSize: 12, color: 'var(--gray-400)', whiteSpace: 'nowrap' }}>{formatDateTime(n.createdAt)}</span>
                </div>
                <p style={{ fontSize: 14, color: 'var(--gray-600)', marginTop: 6, whiteSpace: 'pre-line' }}>{n.message}</p>
              </div>
            ))}
          </div>
        )}

        {totalPages > 1 && (
          <Pagination page={page} totalPages={totalPages} totalItems={totalItems} pageSize={PAGE_SIZE} onPageChange={setPage} />
        )}
      </main>
    </div>
  )
}
