import { useState, useEffect, useCallback } from 'react'
import Navbar from '../components/Navbar'
import BookingStatusBadge from '../components/BookingStatusBadge'
import Pagination from '../components/Pagination'
import EditBookingModal from '../components/EditBookingModal'
import { bookingAPI } from '../services/api'

// ── Constantes ───────────────────────────────────────────────────────────────

const STATUS_OPTIONS = [
  { value: '',           label: 'Toutes les réservations' },
  { value: 'EN_ATTENTE', label: '⏳ En attente' },
  { value: 'CONFIRMEE',  label: '✅ Confirmée' },
  { value: 'REFUSEE',    label: '🚫 Refusée' },
  { value: 'EXPIREE',    label: '⌛ Expirée' },
  { value: 'ANNULEE',    label: '❌ Annulée' },
]

const WAITLIST_LABELS = {
  ACTIVE:  { label: 'En file',  bg: 'rgba(56,189,248,.16)', color: '#7DD3FC' },
  SERVIE:  { label: 'Servie',   bg: 'rgba(74,222,128,.16)', color: '#86EFAC' },
  ANNULEE: { label: 'Retirée',  bg: 'rgba(255,255,255,.06)', color: '#AAB5C8' },
  EXPIREE: { label: 'Expirée',  bg: 'rgba(255,255,255,.06)', color: '#CBD5E1' },
}

const PAGE_SIZE = 10

// ── Helpers ──────────────────────────────────────────────────────────────────

function formatDateOnly(iso) {
  if (!iso) return '—'
  return new Date(iso).toLocaleDateString('fr-FR', {
    day: '2-digit', month: 'short', year: 'numeric',
  })
}

function isPast(isoEnd) {
  return isoEnd && new Date(isoEnd) < new Date()
}

/** D4 — Annulable : EN_ATTENTE ou CONFIRMEE, et le créneau n'a pas commencé */
function isCancellable(booking) {
  if (booking.status !== 'EN_ATTENTE' && booking.status !== 'CONFIRMEE') return false
  return new Date(booking.startTime) > new Date()
}

/** SC-125 / D4 — Modifiable : seulement EN_ATTENTE, et le créneau n'a pas commencé */
function isEditable(booking) {
  return booking.status === 'EN_ATTENTE' && new Date(booking.startTime) > new Date()
}

function formatDateTime(iso) {
  if (!iso) return '—'
  return new Date(iso).toLocaleString('fr-FR', {
    day: '2-digit', month: 'short', hour: '2-digit', minute: '2-digit',
  })
}

// ── Composant principal ───────────────────────────────────────────────────────

export default function MesReservations() {

  const [bookings,     setBookings]     = useState([])
  const [page,         setPage]         = useState(0)
  const [totalPages,   setTotalPages]   = useState(0)
  const [totalItems,   setTotalItems]   = useState(0)
  const [status,       setStatus]       = useState('')
  const [loading,      setLoading]      = useState(true)
  const [error,        setError]        = useState(null)
  // SC-126 — notification globale après annulation
  const [notification, setNotification] = useState(null) // { type: 'success'|'error', message }
  // D2 — inscriptions sur liste d'attente
  const [waitlist,     setWaitlist]     = useState([])

  // SC-125 — demande en cours de modification
  const [editing,      setEditing]      = useState(null)

  // ── Chargement ──────────────────────────────────────────────────────────

  const loadBookings = useCallback(async (currentPage, currentStatus) => {
    setLoading(true)
    setError(null)
    try {
      const params = {
        page: currentPage,
        size: PAGE_SIZE,
        sort: 'startTime,desc',
        ...(currentStatus ? { status: currentStatus } : {}),
      }
      const res = await bookingAPI.getMyBookings(params)
      setBookings(res.data.content)
      setTotalPages(res.data.totalPages)
      setTotalItems(res.data.totalElements)
    } catch (err) {
      if (err.response?.status !== 401) {
        setError('Impossible de charger vos réservations. Veuillez réessayer.')
      }
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    loadBookings(page, status)
  }, [page, status, loadBookings])

  const loadWaitlist = useCallback(async () => {
    try {
      const res = await bookingAPI.getMyWaitlist({ page: 0, size: 20 })
      setWaitlist(res.data.content)
    } catch { setWaitlist([]) }
  }, [])

  useEffect(() => { loadWaitlist() }, [loadWaitlist])

  /** D2 — quitter une liste d'attente */
  const handleLeaveWaitlist = async (entryId) => {
    try {
      await bookingAPI.leaveWaitlist(entryId)
      setNotification({ type: 'success', message: "Vous avez quitté la liste d'attente." })
      loadWaitlist()
    } catch (err) {
      setNotification({ type: 'error', message: err.response?.data?.message || 'Action impossible.' })
    }
    setTimeout(() => setNotification(null), 6000)
  }

  // ── Handlers ────────────────────────────────────────────────────────────

  const handleStatusChange = (newStatus) => {
    setStatus(newStatus)
    setPage(0)
  }

  const handlePageChange = (newPage) => {
    setPage(newPage)
    window.scrollTo({ top: 0, behavior: 'smooth' })
  }

  /** SC-126 — appelé par BookingRow après confirmation de l'utilisateur */
  const handleCancel = async (bookingId) => {
    try {
      await bookingAPI.cancel(bookingId)
      setNotification({ type: 'success', message: '✅ Réservation annulée avec succès.' })
      loadBookings(page, status)
      loadWaitlist()
    } catch (err) {
      setNotification({
        type: 'error',
        message: err.response?.data?.message || "Impossible d'annuler cette réservation.",
      })
    }
    setTimeout(() => setNotification(null), 6000)
  }

  /** SC-125 — appelé par EditBookingModal après enregistrement */
  const handleSaved = () => {
    setEditing(null)
    setNotification({ type: 'success', message: '✅ Réservation modifiée avec succès.' })
    window.scrollTo({ top: 0, behavior: 'smooth' })
    loadBookings(page, status)
    setTimeout(() => setNotification(null), 6000)
  }

  // ── Rendu ────────────────────────────────────────────────────────────────

  return (
    <div style={{ minHeight: '100vh', background: 'rgba(56,189,248,.16)' }}>
      <Navbar />

      <main className="dashboard">

        {/* ── En-tête ─────────────────────────────────────────────────────── */}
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
              Mes activités
            </div>
            <h1 style={{ fontSize: 26, fontWeight: 800, margin: 0 }}>
              📅 Mes réservations
            </h1>
            <p style={{ opacity: 0.85, marginTop: 6, fontSize: 15 }}>
              Consultez l'ensemble de vos réservations de salles passées et à venir.
            </p>
          </div>
          {!loading && (
            <div style={{
              background: 'rgba(255,255,255,0.15)',
              borderRadius: 12,
              padding: '12px 20px',
              textAlign: 'center',
            }}>
              <div style={{ fontSize: 28, fontWeight: 800 }}>{totalItems}</div>
              <div style={{ fontSize: 12, opacity: 0.9 }}>
                réservation{totalItems !== 1 ? 's' : ''}
                {status
                  ? ` (${STATUS_OPTIONS.find(o => o.value === status)?.label?.replace(/^[^ ]+ /, '')})`
                  : ' au total'}
              </div>
            </div>
          )}
        </div>

        {/* ── Notification SC-126 ──────────────────────────────────────────── */}
        {notification && (
          <div
            className={`alert ${notification.type === 'success' ? 'alert-success' : 'alert-error'}`}
            style={{ marginBottom: 20 }}
          >
            {notification.message}
          </div>
        )}

        {/* ── Filtre par statut ────────────────────────────────────────────── */}
        <div className="profile-card" style={{ marginBottom: 24, padding: '16px 24px' }}>
          <div style={{ display: 'flex', alignItems: 'center', gap: 12, flexWrap: 'wrap' }}>
            <span style={{ fontSize: 14, fontWeight: 600, color: 'var(--gray-700)', whiteSpace: 'nowrap' }}>
              Filtrer par statut :
            </span>
            <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
              {STATUS_OPTIONS.map(opt => (
                <button
                  key={opt.value}
                  onClick={() => handleStatusChange(opt.value)}
                  style={{
                    padding: '7px 16px',
                    borderRadius: 20,
                    fontSize: 13,
                    fontWeight: 600,
                    border: status === opt.value
                      ? '2px solid var(--primary)'
                      : '2px solid var(--gray-200)',
                    background: status === opt.value ? 'var(--primary-light)' : 'rgba(255,255,255,.07)',
                    color:      status === opt.value ? 'var(--primary)'       : 'var(--gray-600)',
                    cursor: 'pointer',
                    transition: 'all 0.15s',
                  }}
                >
                  {opt.label}
                </button>
              ))}
            </div>
          </div>
        </div>

        {/* ── Contenu ─────────────────────────────────────────────────────── */}

        {loading && (
          <div style={{ textAlign: 'center', padding: '60px 0', color: 'var(--gray-400)' }}>
            <div className="spinner" style={{
              borderTopColor: 'var(--primary)', borderColor: 'var(--gray-200)',
              width: 36, height: 36, margin: '0 auto',
            }} />
            <p style={{ marginTop: 16 }}>Chargement de vos réservations...</p>
          </div>
        )}

        {!loading && error && (
          <div className="alert alert-error" style={{ marginBottom: 24 }}>
            {error}
            <button
              onClick={() => loadBookings(page, status)}
              style={{ marginLeft: 12, fontWeight: 600, background: 'none', border: 'none', cursor: 'pointer', color: 'inherit', textDecoration: 'underline' }}
            >
              Réessayer
            </button>
          </div>
        )}

        {!loading && !error && bookings.length === 0 && (
          <div className="profile-card" style={{ textAlign: 'center', padding: '56px 32px' }}>
            <div style={{ fontSize: 48, marginBottom: 16 }}>📭</div>
            <h3 style={{ color: 'var(--gray-700)', marginBottom: 8 }}>
              {status
                ? `Aucune réservation avec le statut « ${STATUS_OPTIONS.find(o => o.value === status)?.label?.replace(/^[^ ]+ /, '')} »`
                : "Vous n'avez aucune réservation"}
            </h3>
            <p style={{ color: 'var(--gray-500)', fontSize: 14 }}>
              {status
                ? 'Essayez un autre filtre pour voir vos autres réservations.'
                : 'Vos prochaines réservations de salles apparaîtront ici.'}
            </p>
            {status && (
              <button
                className="btn btn-outline"
                style={{ marginTop: 20, width: 'auto', padding: '10px 24px' }}
                onClick={() => handleStatusChange('')}
              >
                Voir toutes les réservations
              </button>
            )}
          </div>
        )}

        {!loading && !error && bookings.length > 0 && (
          <>
            <div className="profile-card" style={{ padding: 0, overflow: 'hidden', marginBottom: 24 }}>

              {/* En-tête tableau — 5 colonnes avec Actions */}
              <div style={{
                display: 'grid',
                gridTemplateColumns: '2fr 1.4fr 1.4fr 1fr 110px',
                padding: '12px 24px',
                background: 'var(--gray-100)',
                borderBottom: '1px solid var(--gray-200)',
                fontSize: 12,
                fontWeight: 700,
                color: 'var(--gray-500)',
                textTransform: 'uppercase',
                letterSpacing: 0.5,
                gap: 12,
              }}>
                <span>Salle</span>
                <span>Date de début</span>
                <span>Date de fin</span>
                <span>Statut</span>
                <span>Actions</span>
              </div>

              {bookings.map((booking, index) => (
                <BookingRow
                  key={booking.id}
                  booking={booking}
                  isLast={index === bookings.length - 1}
                  onCancel={handleCancel}
                  onEdit={setEditing}
                />
              ))}
            </div>

            {totalPages > 1 && (
              <Pagination
                page={page}
                totalPages={totalPages}
                totalItems={totalItems}
                pageSize={PAGE_SIZE}
                onPageChange={handlePageChange}
              />
            )}
          </>
        )}

        {/* ── D2 — Ma liste d'attente ─────────────────────────────────────── */}
        {waitlist.length > 0 && (
          <div className="profile-card" style={{ marginTop: 24 }}>
            <h2 style={{ marginBottom: 6 }}>⏳ Ma liste d'attente</h2>
            <p style={{ fontSize: 13, color: 'var(--gray-500)', marginBottom: 14 }}>
              Quand un créneau se libère, il est attribué d'abord aux professeurs, puis aux étudiants,
              dans l'ordre d'inscription. Vous êtes prévenu par e-mail.
            </p>
            <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
              {waitlist.map(w => {
                const st = WAITLIST_LABELS[w.status] || { label: w.status, bg: 'rgba(255,255,255,.06)', color: '#7DD3FC' }
                return (
                  <div key={w.id} style={{ display: 'flex', alignItems: 'center', gap: 12, padding: '10px 14px', background: 'var(--gray-100)', borderRadius: 8, flexWrap: 'wrap' }}>
                    <div style={{ flex: 1, minWidth: 180 }}>
                      <div style={{ fontWeight: 600, fontSize: 14 }}>{w.roomName}</div>
                      <div style={{ fontSize: 12, color: 'var(--gray-500)' }}>{w.roomNumber} · {w.buildingName}</div>
                    </div>
                    <div style={{ fontSize: 13, color: 'var(--gray-700)' }}>
                      {formatDateTime(w.startTime)} → {new Date(w.endTime).toLocaleTimeString('fr-FR', { hour: '2-digit', minute: '2-digit' })}
                    </div>
                    <span style={{ background: st.bg, color: st.color, padding: '3px 10px', borderRadius: 20, fontSize: 12, fontWeight: 600 }}>
                      {st.label}{w.status === 'ACTIVE' && w.position ? ` · rang ${w.position}` : ''}
                    </span>
                    {w.status === 'ACTIVE' && (
                      <button
                        onClick={() => handleLeaveWaitlist(w.id)}
                        style={{ padding: '5px 10px', fontSize: 12, fontWeight: 600, borderRadius: 6, border: '1.5px solid var(--gray-200)', background: 'rgba(255,255,255,.07)', color: 'var(--gray-600)', cursor: 'pointer' }}
                      >
                        Quitter
                      </button>
                    )}
                  </div>
                )
              })}
            </div>
          </div>
        )}

        {editing && (
          <EditBookingModal booking={editing} onClose={() => setEditing(null)} onSaved={handleSaved} />
        )}

      </main>
    </div>
  )
}

// ── Sous-composant : ligne de réservation ─────────────────────────────────────

function BookingRow({ booking, isLast, onCancel, onEdit }) {
  const past        = isPast(booking.endTime)
  const cancellable = isCancellable(booking)
  const editable    = isEditable(booking)

  const [confirming, setConfirming] = useState(false)
  const [cancelling, setCancelling] = useState(false)

  const handleCancelClick = () => setConfirming(true)
  const handleAbort       = () => setConfirming(false)
  const handleConfirm     = async () => {
    setCancelling(true)
    setConfirming(false)
    await onCancel(booking.id)
    setCancelling(false)
  }

  return (
    <div
      style={{
        display: 'grid',
        gridTemplateColumns: '2fr 1.4fr 1.4fr 1fr 110px',
        padding: '14px 24px',
        borderBottom: isLast ? 'none' : '1px solid var(--gray-100)',
        alignItems: 'center',
        gap: 12,
        background: past ? 'rgba(0,0,0,0.01)' : 'rgba(255,255,255,.07)',
        transition: 'background 0.1s',
      }}
      onMouseOver={e => e.currentTarget.style.background = 'var(--gray-50)'}
      onMouseOut={e => e.currentTarget.style.background = past ? 'rgba(0,0,0,0.01)' : 'rgba(255,255,255,.07)'}
    >
      {/* Salle */}
      <div>
        <div style={{ fontWeight: 600, fontSize: 14, color: past ? 'var(--gray-500)' : 'var(--gray-800)', marginBottom: 2 }}>
          {booking.roomName}
        </div>
        <div style={{ fontSize: 12, color: 'var(--gray-400)' }}>
          {booking.roomNumber} · {booking.buildingName}
        </div>
        {booking.reason && (
          <div style={{
            fontSize: 11, color: 'var(--gray-400)', marginTop: 2, fontStyle: 'italic',
            overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap', maxWidth: 220,
          }}>
            {booking.reason}
          </div>
        )}
      </div>

      {/* Date début */}
      <div>
        <div style={{ fontSize: 13, fontWeight: 500, color: past ? 'var(--gray-400)' : 'var(--gray-700)' }}>
          {formatDateOnly(booking.startTime)}
        </div>
        <div style={{ fontSize: 12, color: 'var(--gray-400)' }}>
          {new Date(booking.startTime).toLocaleTimeString('fr-FR', { hour: '2-digit', minute: '2-digit' })}
        </div>
      </div>

      {/* Date fin */}
      <div>
        <div style={{ fontSize: 13, fontWeight: 500, color: past ? 'var(--gray-400)' : 'var(--gray-700)' }}>
          {formatDateOnly(booking.endTime)}
        </div>
        <div style={{ fontSize: 12, color: 'var(--gray-400)' }}>
          {new Date(booking.endTime).toLocaleTimeString('fr-FR', { hour: '2-digit', minute: '2-digit' })}
        </div>
      </div>

      {/* Statut */}
      <div style={{ display: 'flex', alignItems: 'flex-start', gap: 4, flexDirection: 'column' }}>
        <BookingStatusBadge status={booking.status} />
        {past && booking.status === 'CONFIRMEE' && (
          <span style={{ fontSize: 10, color: 'var(--gray-400)', fontStyle: 'italic' }}>passée</span>
        )}
        {/* D5 — échéance d'une demande en attente */}
        {booking.status === 'EN_ATTENTE' && booking.expiresAt && (
          <span style={{ fontSize: 10, color: 'var(--gray-500)' }} title="Sans validation du Personnel, la demande expire à cette date">
            expire le {formatDateTime(booking.expiresAt)}
          </span>
        )}
        {/* D3 — motif du refus ou de l'annulation par le Personnel */}
        {booking.decisionReason && (
          <span style={{ fontSize: 10, color: 'var(--gray-500)', fontStyle: 'italic' }}>{booking.decisionReason}</span>
        )}
      </div>

      {/* Actions SC-125 / SC-126 */}
      <div style={{ display: 'flex', flexDirection: 'column', gap: 4 }}>
        {editable && !confirming && (
          <button
            onClick={() => onEdit(booking)}
            disabled={cancelling}
            style={{
              padding: '5px 10px',
              fontSize: 12,
              fontWeight: 600,
              borderRadius: 6,
              border: '1.5px solid rgba(56,189,248,.35)',
              background: 'rgba(56,189,248,.16)',
              color: '#7DD3FC',
              cursor: 'pointer',
              whiteSpace: 'nowrap',
            }}
          >
            ✏️ Modifier
          </button>
        )}

        {cancellable && !confirming && (
          <button
            onClick={handleCancelClick}
            disabled={cancelling}
            style={{
              padding: '5px 10px',
              fontSize: 12,
              fontWeight: 600,
              borderRadius: 6,
              border: '1.5px solid rgba(248,113,113,.35)',
              background: 'rgba(248,113,113,.16)',
              color: '#FCA5A5',
              cursor: 'pointer',
              whiteSpace: 'nowrap',
            }}
          >
            {cancelling ? '...' : '✕ Annuler'}
          </button>
        )}

        {confirming && (
          <div style={{ display: 'flex', flexDirection: 'column', gap: 4 }}>
            <span style={{ fontSize: 11, color: 'var(--gray-600)', fontWeight: 600 }}>Confirmer ?</span>
            <div style={{ display: 'flex', gap: 4 }}>
              <button
                onClick={handleConfirm}
                style={{
                  padding: '4px 8px', fontSize: 11, fontWeight: 700,
                  borderRadius: 5, border: 'none',
                  background: '#DC2626', color: 'white', cursor: 'pointer',
                }}
              >
                Oui
              </button>
              <button
                onClick={handleAbort}
                style={{
                  padding: '4px 8px', fontSize: 11, fontWeight: 600,
                  borderRadius: 5, border: '1px solid var(--gray-200)',
                  background: 'rgba(255,255,255,.07)', color: 'var(--gray-600)', cursor: 'pointer',
                }}
              >
                Non
              </button>
            </div>
          </div>
        )}
      </div>
    </div>
  )
}
