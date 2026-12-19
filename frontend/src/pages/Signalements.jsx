import { useState, useEffect, useCallback } from 'react'
import { Link } from 'react-router-dom'
import Navbar from '../components/Navbar'
import Pagination from '../components/Pagination'
import ConfirmModal from '../components/ConfirmModal'
import { reportAPI } from '../services/api'
import { REPORT_CATEGORIES, REPORT_STATUS, ROLE_LABELS, Pill, formatDateTime } from '../utils/labels'

/**
 * Sprint 4 — SIGNAL — Traitement des signalements par le Personnel.
 * RM-REP-04 : OUVERT → EN_COURS → RESOLU. RM-REP-06 : mettre la salle en maintenance
 * (confirmation demandée si des réservations futures seront annulées, comme sur la fiche salle).
 */
const PAGE_SIZE = 20
const FILTERS = [
  { value: '',         label: 'À traiter (ouverts + en cours)' },
  { value: 'OUVERT',   label: 'Ouverts' },
  { value: 'EN_COURS', label: 'En cours' },
  { value: 'RESOLU',   label: 'Résolus' },
]

export default function Signalements() {
  const [items,      setItems]      = useState([])
  const [status,     setStatus]     = useState('')
  const [page,       setPage]       = useState(0)
  const [totalPages, setTotalPages] = useState(0)
  const [totalItems, setTotalItems] = useState(0)
  const [loading,    setLoading]    = useState(true)
  const [error,      setError]      = useState(null)
  const [notice,     setNotice]     = useState(null)
  const [confirm,    setConfirm]    = useState(null) // { report, message }

  const load = useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      const r = await reportAPI.getAll({ status: status || undefined, page, size: PAGE_SIZE })
      setItems(r.data.content)
      setTotalPages(r.data.totalPages)
      setTotalItems(r.data.totalElements)
    } catch (err) {
      if (err.response?.status !== 401) setError('Impossible de charger les signalements.')
    } finally {
      setLoading(false)
    }
  }, [status, page])

  useEffect(() => { load() }, [load])

  const flash = (type, message) => {
    setNotice({ type, message })
    setTimeout(() => setNotice(null), 6000)
  }

  const changeStatus = async (r, next, comment) => {
    try {
      await reportAPI.changeStatus(r.id, next, comment)
      flash('success', `Signalement #${r.id} : ${REPORT_STATUS[next].label.toLowerCase()}. L'auteur a été notifié.`)
      load()
    } catch (err) {
      flash('error', err.response?.data?.message || 'Mise à jour impossible.')
    }
  }

  const maintenance = async (r, confirmCancellation = false) => {
    try {
      await reportAPI.maintenance(r.id, confirmCancellation)
      setConfirm(null)
      flash('success', `Salle ${r.roomNumber} mise en maintenance.`)
      load()
    } catch (err) {
      const data = err.response?.data
      if (err.response?.status === 409 && data?.confirmationRequired) {
        setConfirm({ report: r, message: data.message })
      } else {
        setConfirm(null)
        flash('error', data?.message || 'Mise en maintenance impossible.')
      }
    }
  }

  // RM-REP-08 — équipement en panne, la salle reste réservable
  const equipmentOutOfOrder = async (r) => {
    try {
      await reportAPI.markEquipmentOutOfOrder(r.id)
      flash('success', `« ${r.equipmentName} » marqué en panne. La salle ${r.roomNumber} reste réservable.`)
      load()
    } catch (err) {
      flash('error', err.response?.data?.message || 'Mise en panne impossible.')
    }
  }

  return (
    <div style={{ minHeight: '100vh', background: 'rgba(56,189,248,.16)' }}>
      <Navbar />
      <main className="dashboard">
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 12, marginBottom: 20 }}>
          <div>
            <h1 style={{ fontSize: 24, fontWeight: 800 }}>🛠️ Signalements</h1>
            <p style={{ color: 'var(--gray-500)', fontSize: 14, marginTop: 4 }}>
              Les plus anciens d'abord. Chaque changement de statut est notifié à l'auteur.
            </p>
          </div>
          <select value={status} onChange={e => { setPage(0); setStatus(e.target.value) }}
                  style={{ padding: '8px 12px', borderRadius: 8, border: '1px solid var(--gray-300)' }}>
            {FILTERS.map(f => <option key={f.value} value={f.value}>{f.label}</option>)}
          </select>
        </div>

        {notice && <div className={`alert ${notice.type === 'success' ? 'alert-success' : 'alert-error'}`}>{notice.message}</div>}
        {error && <div className="alert alert-error">{error}</div>}
        {loading && <div style={{ textAlign: 'center', padding: 40, color: 'var(--gray-400)' }}>Chargement…</div>}

        {!loading && !error && items.length === 0 && (
          <div className="profile-card" style={{ textAlign: 'center', padding: '48px 24px' }}>
            <div style={{ fontSize: 40 }}>🎉</div>
            <p style={{ color: 'var(--gray-600)', marginTop: 8 }}>Aucun signalement dans cette liste.</p>
          </div>
        )}

        <div style={{ display: 'flex', flexDirection: 'column', gap: 12, marginBottom: 20 }}>
          {!loading && items.map(r => (
            <ReportCard key={r.id} report={r} onStatus={changeStatus} onMaintenance={maintenance}
                        onEquipmentOutOfOrder={equipmentOutOfOrder} />
          ))}
        </div>

        {totalPages > 1 && (
          <Pagination page={page} totalPages={totalPages} totalItems={totalItems} pageSize={PAGE_SIZE} onPageChange={setPage} />
        )}

        <ConfirmModal
          isOpen={!!confirm}
          title="Annuler les réservations à venir ?"
          message={confirm?.message}
          confirmLabel="Mettre en maintenance et annuler"
          danger
          onConfirm={() => maintenance(confirm.report, true)}
          onCancel={() => setConfirm(null)}
        />
      </main>
    </div>
  )
}

function ReportCard({ report: r, onStatus, onMaintenance, onEquipmentOutOfOrder }) {
  const [comment, setComment] = useState('')
  const [busy,    setBusy]    = useState(false)
  const st = REPORT_STATUS[r.status]
  const run = async (fn) => { setBusy(true); await fn(); setBusy(false); setComment('') }
  const small = { width: 'auto', padding: '7px 14px', fontSize: 13 }

  return (
    <div className="profile-card" style={{ padding: '16px 20px' }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', gap: 12, flexWrap: 'wrap' }}>
        <div>
          <span style={{ fontSize: 12, color: 'var(--gray-400)' }}>#{r.id}</span>{' '}
          <strong>
            <Link to={`/rooms/${r.roomId}`} style={{ color: 'var(--gray-800)', textDecoration: 'none' }}>
              {r.roomNumber}{r.roomName ? ` — ${r.roomName}` : ''}
            </Link>
          </strong>
          <span style={{ fontSize: 12, color: 'var(--gray-500)' }}> · {r.buildingName}</span>
          <div style={{ fontSize: 13, marginTop: 2 }}>
            {REPORT_CATEGORIES[r.category] || r.category}
            {r.equipmentName && <span style={{ color: 'var(--gray-600)' }}> · 🔌 {r.equipmentName}{!r.equipmentId && ' (supprimé)'}</span>}
          </div>
        </div>
        <div style={{ display: 'flex', gap: 6, alignItems: 'flex-start', flexWrap: 'wrap' }}>
          {r.roomStatus === 'EN_MAINTENANCE' && <Pill bg="rgba(56,189,248,.16)" color="#7DD3FC">🔧 Salle en maintenance</Pill>}
          {r.equipmentId && r.equipmentFunctional === false && <Pill bg="rgba(248,113,113,.16)" color="#FCA5A5">⛔ Équipement en panne</Pill>}
          <Pill bg={st.bg} color={st.color}>{st.label}</Pill>
        </div>
      </div>

      <p style={{ fontSize: 14, color: 'var(--gray-700)', marginTop: 10 }}>{r.description}</p>
      <div style={{ fontSize: 12, color: 'var(--gray-400)', marginTop: 6 }}>
        {r.reporterName} ({ROLE_LABELS[r.reporterRole] || r.reporterRole}) · {formatDateTime(r.createdAt)}
      </div>
      {r.staffComment && (
        <div style={{ marginTop: 8, padding: '8px 12px', background: 'var(--gray-100)', borderRadius: 8, fontSize: 13 }}>
          💬 {r.staffComment}
        </div>
      )}

      {r.status !== 'RESOLU' && (
        <div style={{ marginTop: 12, display: 'flex', gap: 8, flexWrap: 'wrap', alignItems: 'center' }}>
          <input value={comment} maxLength={500} onChange={e => setComment(e.target.value)}
                 placeholder="Commentaire pour l'auteur (facultatif)"
                 style={{ flex: '1 1 240px', padding: '7px 10px', borderRadius: 8, border: '1px solid var(--gray-300)', fontSize: 13 }} />
          {r.status === 'OUVERT' && (
            <button className="btn btn-outline" style={small} disabled={busy}
                    onClick={() => run(() => onStatus(r, 'EN_COURS', comment))}>▶ Prendre en charge</button>
          )}
          <button className="btn btn-primary" style={small} disabled={busy}
                  onClick={() => run(() => onStatus(r, 'RESOLU', comment))}>✓ Marquer résolu</button>
          {r.equipmentId && r.equipmentFunctional && (
            <button className="btn btn-outline" style={small} disabled={busy}
                    title="L'équipement passe hors service ; il redeviendra disponible quand le signalement sera résolu."
                    onClick={() => run(() => onEquipmentOutOfOrder(r))}>⛔ Marquer l'équipement en panne</button>
          )}
          {r.roomStatus !== 'EN_MAINTENANCE' && (
            <button className="btn btn-danger" style={small} disabled={busy}
                    onClick={() => run(() => onMaintenance(r))}>🔧 Mettre la salle en maintenance</button>
          )}
        </div>
      )}
    </div>
  )
}
