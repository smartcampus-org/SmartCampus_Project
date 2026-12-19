import { useState, useEffect, useCallback } from 'react'
import { useSearchParams } from 'react-router-dom'
import Navbar from '../components/Navbar'
import Pagination from '../components/Pagination'
import { adminAPI } from '../services/api'
import { Pill, formatDateTime, downloadBlob } from '../utils/labels'

/**
 * Sprint 4 — ADMIN — Journal de sécurité : filtres (type, email, résultat, période) et export CSV.
 */
const PAGE_SIZE = 50
const EMPTY = { eventType: '', email: '', outcome: '', from: '', to: '' }

export default function AdminJournal() {
  const [searchParams] = useSearchParams()
  const initial = { ...EMPTY, email: searchParams.get('email') || '' }

  const [form,       setForm]       = useState(initial)
  const [filters,    setFilters]    = useState(initial)
  const [types,      setTypes]      = useState([])
  const [items,      setItems]      = useState([])
  const [page,       setPage]       = useState(0)
  const [totalPages, setTotalPages] = useState(0)
  const [totalItems, setTotalItems] = useState(0)
  const [loading,    setLoading]    = useState(true)
  const [error,      setError]      = useState(null)
  const [exporting,  setExporting]  = useState(false)

  const params = useCallback(() => {
    const p = {}
    Object.entries(filters).forEach(([k, v]) => { if (v) p[k] = v })
    return p
  }, [filters])

  const load = useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      const r = await adminAPI.getAuditLogs({ ...params(), page, size: PAGE_SIZE })
      setItems(r.data.content)
      setTotalPages(r.data.totalPages)
      setTotalItems(r.data.totalElements)
    } catch (err) {
      if (err.response?.status !== 401) setError(err.response?.data?.message || 'Impossible de charger le journal.')
    } finally {
      setLoading(false)
    }
  }, [params, page])

  useEffect(() => { load() }, [load])
  useEffect(() => { adminAPI.getEventTypes().then(r => setTypes(r.data)).catch(() => {}) }, [])

  const apply = (e) => { e.preventDefault(); setPage(0); setFilters(form) }
  const reset = () => { setForm(EMPTY); setFilters(EMPTY); setPage(0) }

  const exportCsv = async () => {
    setExporting(true)
    try {
      const r = await adminAPI.exportAuditLogs(params())
      downloadBlob(r.data, `journal_securite_${new Date().toISOString().slice(0, 10)}.csv`)
    } catch {
      setError("L'export a échoué.")
    } finally {
      setExporting(false)
    }
  }

  const field = { padding: '8px 10px', borderRadius: 8, border: '1px solid var(--gray-300)', fontSize: 14 }
  const set = k => e => setForm({ ...form, [k]: e.target.value })

  return (
    <div style={{ minHeight: '100vh', background: 'rgba(56,189,248,.16)' }}>
      <Navbar />
      <main className="dashboard">
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 16, flexWrap: 'wrap', gap: 12 }}>
          <h1 style={{ fontSize: 24, fontWeight: 800 }}>🛡️ Journal de sécurité</h1>
          <button className="btn btn-outline" style={{ width: 'auto', padding: '8px 16px', fontSize: 14 }} onClick={exportCsv} disabled={exporting}>
            {exporting ? 'Export…' : '⬇️ Exporter en CSV'}
          </button>
        </div>

        <form onSubmit={apply} className="profile-card" style={{ display: 'flex', gap: 10, flexWrap: 'wrap', alignItems: 'flex-end', padding: 16, marginBottom: 16 }}>
          <Labeled label="Événement">
            <select value={form.eventType} onChange={set('eventType')} style={field}>
              <option value="">Tous</option>
              {types.map(t => <option key={t} value={t}>{t}</option>)}
            </select>
          </Labeled>
          <Labeled label="Email contient">
            <input value={form.email} onChange={set('email')} style={field} placeholder="ex : etu.univ.fr" />
          </Labeled>
          <Labeled label="Résultat">
            <select value={form.outcome} onChange={set('outcome')} style={field}>
              <option value="">Tous</option>
              <option value="SUCCESS">Succès</option>
              <option value="FAILURE">Échec</option>
            </select>
          </Labeled>
          <Labeled label="Du"><input type="date" value={form.from} onChange={set('from')} style={field} /></Labeled>
          <Labeled label="Au"><input type="date" value={form.to} onChange={set('to')} style={field} /></Labeled>
          <button className="btn btn-primary" style={{ width: 'auto', padding: '8px 18px', fontSize: 14 }}>Filtrer</button>
          <button type="button" className="btn btn-outline" style={{ width: 'auto', padding: '8px 14px', fontSize: 14 }} onClick={reset}>Effacer</button>
        </form>

        {error && <div className="alert alert-error">{error}</div>}
        <div style={{ fontSize: 13, color: 'var(--gray-500)', marginBottom: 8 }}>{totalItems} entrée(s)</div>

        <div className="profile-card" style={{ padding: 0, overflowX: 'auto', marginBottom: 16 }}>
          <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: 13 }}>
            <thead>
              <tr style={{ background: 'var(--gray-100)', textAlign: 'left' }}>
                {['Date', 'Événement', 'Utilisateur', 'IP', 'Résultat', 'Détails', 'Avant → après'].map(h =>
                  <th key={h} style={{ padding: '10px 12px', whiteSpace: 'nowrap' }}>{h}</th>)}
              </tr>
            </thead>
            <tbody>
              {loading && <tr><td colSpan={7} style={{ padding: 24, textAlign: 'center', color: 'var(--gray-400)' }}>Chargement…</td></tr>}
              {!loading && items.length === 0 && <tr><td colSpan={7} style={{ padding: 24, textAlign: 'center', color: 'var(--gray-500)' }}>Aucune entrée.</td></tr>}
              {!loading && items.map(a => (
                <tr key={a.id} style={{ borderTop: '1px solid var(--gray-100)', verticalAlign: 'top' }}>
                  <td style={{ padding: '8px 12px', whiteSpace: 'nowrap', color: 'var(--gray-500)' }}>{formatDateTime(a.createdAt)}</td>
                  <td style={{ padding: '8px 12px', fontWeight: 600 }}>{a.eventType}</td>
                  <td style={{ padding: '8px 12px' }}>{a.email}</td>
                  <td style={{ padding: '8px 12px', color: 'var(--gray-500)' }}>{a.ipAddress}</td>
                  <td style={{ padding: '8px 12px' }}>
                    {a.outcome === 'FAILURE'
                      ? <Pill bg="rgba(248,113,113,.16)" color="#FCA5A5">Échec</Pill>
                      : <Pill bg="rgba(74,222,128,.16)" color="#86EFAC">Succès</Pill>}
                  </td>
                  <td style={{ padding: '8px 12px' }}>{a.details}</td>
                  <td style={{ padding: '8px 12px', color: 'var(--gray-500)', fontSize: 12 }}>
                    {(a.beforeState || a.afterState) ? `${a.beforeState || '—'} → ${a.afterState || '—'}` : ''}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>

        {totalPages > 1 && (
          <Pagination page={page} totalPages={totalPages} totalItems={totalItems} pageSize={PAGE_SIZE} onPageChange={setPage} />
        )}
      </main>
    </div>
  )
}

function Labeled({ label, children }) {
  return (
    <label style={{ display: 'flex', flexDirection: 'column', gap: 4, fontSize: 12, color: 'var(--gray-500)' }}>
      {label}
      {children}
    </label>
  )
}
