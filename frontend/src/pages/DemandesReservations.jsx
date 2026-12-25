import { useState, useEffect, useCallback } from 'react'
import { Link } from 'react-router-dom'
import Navbar from '../components/Navbar'
import Pagination from '../components/Pagination'
import { bookingAPI } from '../services/api'

/**
 * D3 — Demandes de réservation des étudiants à valider ou refuser par le Personnel.
 * D5 — Chaque demande affiche son échéance : sans réponse, elle expire automatiquement.
 * Sprint 5 — RM-PERS-02 — Sélection multiple : confirmer ou refuser plusieurs demandes d'un coup,
 * avec un seul motif pour les refus. Chaque demande est traitée séparément.
 */

const PAGE_SIZE = 20

function formatDateTime(iso) {
  if (!iso) return '—'
  return new Date(iso).toLocaleString('fr-FR', {
    weekday: 'short', day: '2-digit', month: 'short', hour: '2-digit', minute: '2-digit',
  })
}

function hoursLeft(iso) {
  if (!iso) return null
  const ms = new Date(iso) - new Date()
  return Math.max(0, Math.round(ms / 36e5 * 10) / 10)
}

export default function DemandesReservations() {
  const [items,      setItems]      = useState([])
  const [page,       setPage]       = useState(0)
  const [totalPages, setTotalPages] = useState(0)
  const [totalItems, setTotalItems] = useState(0)
  const [loading,    setLoading]    = useState(true)
  const [error,      setError]      = useState(null)
  const [notice,     setNotice]     = useState(null)
  // Sprint 5 — sélection pour le traitement groupé
  const [selected,   setSelected]   = useState(() => new Set())
  const [bulkReason, setBulkReason] = useState('')
  const [bulkMode,   setBulkMode]   = useState(null)   // null | 'REJECT'
  const [bulkBusy,   setBulkBusy]   = useState(false)
  const [failures,   setFailures]   = useState([])

  const load = useCallback(async (p) => {
    setLoading(true)
    setError(null)
    try {
      const res = await bookingAPI.getPending({ page: p, size: PAGE_SIZE })
      setItems(res.data.content)
      setSelected(new Set())
      setTotalPages(res.data.totalPages)
      setTotalItems(res.data.totalElements)
    } catch (err) {
      if (err.response?.status !== 401) setError('Impossible de charger les demandes.')
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => { load(page) }, [page, load])

  const flash = (type, message) => {
    setNotice({ type, message })
    setTimeout(() => setNotice(null), 6000)
  }

  const handleApprove = async (b) => {
    try {
      await bookingAPI.approve(b.id)
      flash('success', `Demande de ${b.userName} confirmée (salle ${b.roomNumber}).`)
      load(page)
    } catch (err) {
      flash('error', err.response?.data?.message || 'Validation impossible.')
      load(page)
    }
  }

  const handleReject = async (b, reason) => {
    try {
      await bookingAPI.reject(b.id, reason)
      flash('success', `Demande de ${b.userName} refusée.`)
      load(page)
    } catch (err) {
      flash('error', err.response?.data?.message || 'Refus impossible.')
      load(page)
    }
  }

  const toggle = (id) => setSelected(prev => {
    const next = new Set(prev)
    next.has(id) ? next.delete(id) : next.add(id)
    return next
  })
  const allSelected = items.length > 0 && items.every(b => selected.has(b.id))
  const toggleAll = () => setSelected(allSelected ? new Set() : new Set(items.map(b => b.id)))

  const runBulk = async (action) => {
    setBulkBusy(true)
    setFailures([])
    try {
      const res = await bookingAPI.bulkDecision([...selected], action, action === 'REJECT' ? bulkReason : undefined)
      const { succeeded, failed, results } = res.data
      const verb = action === 'APPROVE' ? 'confirmée(s)' : 'refusée(s)'
      flash(failed ? 'error' : 'success',
            `${succeeded} demande(s) ${verb}` + (failed ? `, ${failed} non traitée(s) : voir le détail ci-dessous.` : '.'))
      setFailures(results.filter(r => !r.success))
      setBulkMode(null)
      setBulkReason('')
      load(page)
    } catch (err) {
      flash('error', err.response?.data?.message || 'Traitement groupé impossible.')
    } finally {
      setBulkBusy(false)
    }
  }

  return (
    <div style={{ minHeight: '100vh', background: 'rgba(56,189,248,.16)' }}>
      <Navbar />
      <main className="dashboard">

        <div style={{
          background: 'linear-gradient(135deg, rgba(74,222,128,.26) 0%, rgba(167,139,250,.14) 100%)',
          borderRadius: 'var(--radius)', padding: '28px 32px', marginBottom: 28,
          display: 'flex', alignItems: 'center', justifyContent: 'space-between',
          color: 'white', flexWrap: 'wrap', gap: 16,
        }}>
          <div>
            <div style={{ fontSize: 13, opacity: 0.8, marginBottom: 4, textTransform: 'uppercase', letterSpacing: 1 }}>
              Gestion des salles
            </div>
            <h1 style={{ fontSize: 26, fontWeight: 800, margin: 0 }}>✅ Demandes à valider</h1>
            <p style={{ opacity: 0.85, marginTop: 6, fontSize: 15 }}>
              Sans réponse, une demande expire automatiquement (délais réglés par l'Administrateur).
            </p>
          </div>
          {!loading && (
            <div style={{ background: 'rgba(255,255,255,0.15)', borderRadius: 12, padding: '12px 20px', textAlign: 'center' }}>
              <div style={{ fontSize: 28, fontWeight: 800 }}>{totalItems}</div>
              <div style={{ fontSize: 12, opacity: 0.9 }}>en attente</div>
            </div>
          )}
        </div>

        {notice && (
          <div className={`alert ${notice.type === 'success' ? 'alert-success' : 'alert-error'}`} style={{ marginBottom: 20 }}>
            {notice.message}
          </div>
        )}

        {loading && (
          <div style={{ textAlign: 'center', padding: '60px 0' }}>
            <div className="spinner" style={{ borderTopColor: 'var(--primary)', borderColor: 'var(--gray-200)', width: 36, height: 36, margin: '0 auto' }} />
          </div>
        )}

        {!loading && error && <div className="alert alert-error">{error}</div>}

        {!loading && !error && items.length === 0 && (
          <div className="profile-card" style={{ textAlign: 'center', padding: '56px 32px' }}>
            <div style={{ fontSize: 48, marginBottom: 16 }}>🎉</div>
            <h3 style={{ color: 'var(--gray-700)' }}>Aucune demande en attente</h3>
          </div>
        )}

        {failures.length > 0 && (
          <div className="alert alert-error" style={{ marginBottom: 20 }}>
            <strong>Demandes non traitées :</strong>
            <ul style={{ margin: '6px 0 0 18px' }}>
              {failures.map(f => <li key={f.id}>#{f.id} : {f.message}</li>)}
            </ul>
          </div>
        )}

        {!loading && !error && items.length > 0 && (
          <>
            {/* Sprint 5 — RM-PERS-02 : barre de traitement groupé */}
            <div className="profile-card" style={{ padding: '12px 16px', marginBottom: 12, display: 'flex',
                  alignItems: 'center', gap: 12, flexWrap: 'wrap' }}>
              <label style={{ display: 'flex', alignItems: 'center', gap: 8, fontSize: 14, cursor: 'pointer' }}>
                <input type="checkbox" checked={allSelected} onChange={toggleAll} />
                Tout sélectionner sur cette page
              </label>
              <span style={{ fontSize: 13, color: 'var(--gray-500)' }}>{selected.size} sélectionnée(s)</span>
              <div style={{ flex: 1 }} />
              <button className="btn btn-primary" disabled={!selected.size || bulkBusy}
                      style={{ width: 'auto', padding: '8px 16px', fontSize: 13 }}
                      onClick={() => runBulk('APPROVE')}>
                ✓ Confirmer la sélection
              </button>
              <button className="btn btn-outline" disabled={!selected.size || bulkBusy}
                      style={{ width: 'auto', padding: '8px 16px', fontSize: 13 }}
                      onClick={() => setBulkMode(bulkMode ? null : 'REJECT')}>
                ✕ Refuser la sélection
              </button>
              {bulkMode === 'REJECT' && (
                <div style={{ flexBasis: '100%', display: 'flex', gap: 8, flexWrap: 'wrap', alignItems: 'center' }}>
                  <input value={bulkReason} maxLength={300} onChange={e => setBulkReason(e.target.value)}
                         placeholder="Motif commun envoyé à chaque étudiant (obligatoire)"
                         style={{ flex: '1 1 260px', padding: '8px 10px', borderRadius: 8, border: '1px solid var(--gray-300)' }} />
                  <button className="btn btn-danger" disabled={bulkBusy || !bulkReason.trim()}
                          style={{ width: 'auto', padding: '8px 16px', fontSize: 13 }}
                          onClick={() => runBulk('REJECT')}>
                    Refuser {selected.size} demande(s)
                  </button>
                </div>
              )}
            </div>

            <div style={{ display: 'flex', flexDirection: 'column', gap: 12, marginBottom: 24 }}>
              {items.map(b => (
                <PendingCard key={b.id} booking={b} onApprove={handleApprove} onReject={handleReject}
                             selected={selected.has(b.id)} onToggle={() => toggle(b.id)} />
              ))}
            </div>
            {totalPages > 1 && (
              <Pagination page={page} totalPages={totalPages} totalItems={totalItems}
                          pageSize={PAGE_SIZE} onPageChange={setPage} />
            )}
          </>
        )}
      </main>
    </div>
  )
}

function PendingCard({ booking: b, onApprove, onReject, selected, onToggle }) {
  const [rejecting, setRejecting] = useState(false)
  const [reason,    setReason]    = useState('')
  const [busy,      setBusy]      = useState(false)
  const left = hoursLeft(b.expiresAt)

  const run = async (fn) => { setBusy(true); await fn(); setBusy(false) }

  return (
    <div className="profile-card" style={{ padding: '16px 20px', outline: selected ? '2px solid var(--primary)' : 'none' }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', gap: 16, flexWrap: 'wrap' }}>
        <input type="checkbox" checked={!!selected} onChange={onToggle} aria-label={`Sélectionner la demande ${b.id}`}
               style={{ alignSelf: 'flex-start', marginTop: 4, width: 18, height: 18 }} />
        <div style={{ minWidth: 220, flex: 1 }}>
          <div style={{ fontWeight: 700, fontSize: 15 }}>
            <Link to={`/rooms/${b.roomId}`} style={{ color: 'var(--gray-800)', textDecoration: 'none' }}>
              {b.roomNumber} — {b.roomName}
            </Link>
          </div>
          <div style={{ fontSize: 12, color: 'var(--gray-500)' }}>{b.buildingName} · {b.roomCapacity} places</div>
          <div style={{ fontSize: 14, marginTop: 6 }}>
            {formatDateTime(b.startTime)} → {new Date(b.endTime).toLocaleTimeString('fr-FR', { hour: '2-digit', minute: '2-digit' })}
          </div>
          {b.reason && <div style={{ fontSize: 12, color: 'var(--gray-500)', fontStyle: 'italic', marginTop: 2 }}>« {b.reason} »</div>}
        </div>
        <div style={{ minWidth: 180 }}>
          <div style={{ fontWeight: 600, fontSize: 14 }}>{b.userName}</div>
          <div style={{ fontSize: 12, color: 'var(--gray-500)' }}>{b.userEmail}</div>
          <div style={{ fontSize: 12, marginTop: 6, color: left !== null && left < 3 ? '#FCA5A5' : 'var(--gray-600)', fontWeight: 600 }}>
            ⌛ expire le {formatDateTime(b.expiresAt)}{left !== null ? ` (dans ${left} h)` : ''}
          </div>
        </div>
        <div style={{ display: 'flex', flexDirection: 'column', gap: 6, minWidth: 150 }}>
          {!rejecting && (
            <>
              <button className="btn btn-primary" disabled={busy} style={{ width: 'auto', padding: '8px 16px', fontSize: 13 }}
                      onClick={() => run(() => onApprove(b))}>
                ✓ Confirmer
              </button>
              <button className="btn btn-outline" disabled={busy} style={{ width: 'auto', padding: '8px 16px', fontSize: 13 }}
                      onClick={() => setRejecting(true)}>
                ✕ Refuser
              </button>
            </>
          )}
        </div>
      </div>

      {rejecting && (
        <div style={{ marginTop: 12, padding: 12, background: 'var(--gray-100)', borderRadius: 8 }}>
          <div className="form-group" style={{ marginBottom: 8 }}>
            <label>Motif du refus (envoyé à l'étudiant, obligatoire)</label>
            <input value={reason} maxLength={300} onChange={e => setReason(e.target.value)}
                   placeholder="ex : salle réservée pour un examen" />
          </div>
          <div style={{ display: 'flex', gap: 8 }}>
            <button className="btn btn-danger" disabled={busy || !reason.trim()} style={{ width: 'auto', padding: '8px 16px', fontSize: 13 }}
                    onClick={() => run(() => onReject(b, reason))}>
              Confirmer le refus
            </button>
            <button className="btn btn-outline" style={{ width: 'auto', padding: '8px 16px', fontSize: 13 }}
                    onClick={() => { setRejecting(false); setReason('') }}>
              Annuler
            </button>
          </div>
        </div>
      )}
    </div>
  )
}
