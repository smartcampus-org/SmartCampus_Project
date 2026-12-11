import { useState, useEffect, useCallback } from 'react'
import Navbar from '../components/Navbar'
import BookingStatusBadge from '../components/BookingStatusBadge'
import Pagination from '../components/Pagination'
import { bookingAPI } from '../services/api'

// ── Constantes ───────────────────────────────────────────────────────────────

const STATUS_OPTIONS = [
  { value: '',           label: 'Toutes les réservations' },
  { value: 'EN_ATTENTE', label: '⏳ En attente' },
  { value: 'CONFIRMEE',  label: '✅ Confirmée' },
  { value: 'ANNULEE',    label: '❌ Annulée' },
]

const PAGE_SIZE = 10

// ── Helpers ──────────────────────────────────────────────────────────────────

function formatDateOnly(iso) {
  if (!iso) return '—'
  const d = new Date(iso)
  return d.toLocaleDateString('fr-FR', {
    day: '2-digit', month: 'short', year: 'numeric',
  })
}

function isPast(isoEnd) {
  return isoEnd && new Date(isoEnd) < new Date()
}

// ── Composant principal ───────────────────────────────────────────────────────

export default function MesReservations() {

  // État local
  const [bookings,    setBookings]    = useState([])
  const [page,        setPage]        = useState(0)
  const [totalPages,  setTotalPages]  = useState(0)
  const [totalItems,  setTotalItems]  = useState(0)
  const [status,      setStatus]      = useState('')
  const [loading,     setLoading]     = useState(true)
  const [error,       setError]       = useState(null)

  // ── Chargement des données ───────────────────────────────────────────────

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

  // ── Handlers ────────────────────────────────────────────────────────────

  const handleStatusChange = (newStatus) => {
    setStatus(newStatus)
    setPage(0) // reset pagination quand on filtre
  }

  const handlePageChange = (newPage) => {
    setPage(newPage)
    window.scrollTo({ top: 0, behavior: 'smooth' })
  }

  // ── Rendu ────────────────────────────────────────────────────────────────

  return (
    <div style={{ minHeight: '100vh', background: '#f0f4f8' }}>
      <Navbar />

      <main className="dashboard">

        {/* ── En-tête ─────────────────────────────────────────────────────── */}
        <div style={{
          background: 'linear-gradient(135deg, #1d4ed8 0%, #06b6d4 100%)',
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
                {status ? ` (${STATUS_OPTIONS.find(o => o.value === status)?.label?.replace(/^[^ ]+ /, '')})` : ' au total'}
              </div>
            </div>
          )}
        </div>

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
                    background: status === opt.value ? 'var(--primary-light)' : 'white',
                    color: status === opt.value ? 'var(--primary)' : 'var(--gray-600)',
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

        {/* ── Contenu principal ───────────────────────────────────────────── */}

        {/* État : chargement */}
        {loading && (
          <div style={{ textAlign: 'center', padding: '60px 0', color: 'var(--gray-400)' }}>
            <div className="spinner" style={{
              borderTopColor: 'var(--primary)',
              borderColor: 'var(--gray-200)',
              width: 36, height: 36,
              margin: '0 auto',
            }} />
            <p style={{ marginTop: 16 }}>Chargement de vos réservations...</p>
          </div>
        )}

        {/* État : erreur */}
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

        {/* État : liste vide */}
        {!loading && !error && bookings.length === 0 && (
          <div className="profile-card" style={{ textAlign: 'center', padding: '56px 32px' }}>
            <div style={{ fontSize: 48, marginBottom: 16 }}>📭</div>
            <h3 style={{ color: 'var(--gray-700)', marginBottom: 8 }}>
              {status
                ? `Aucune réservation avec le statut « ${STATUS_OPTIONS.find(o => o.value === status)?.label?.replace(/^[^ ]+ /, '')} »`
                : 'Vous n\'avez aucune réservation'}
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

        {/* État : liste remplie */}
        {!loading && !error && bookings.length > 0 && (
          <>
            <div className="profile-card" style={{ padding: 0, overflow: 'hidden', marginBottom: 24 }}>

              {/* En-tête tableau */}
              <div style={{
                display: 'grid',
                gridTemplateColumns: '2fr 1.5fr 1.5fr 1fr',
                padding: '12px 24px',
                background: 'var(--gray-100)',
                borderBottom: '1px solid var(--gray-200)',
                fontSize: 12,
                fontWeight: 700,
                color: 'var(--gray-500)',
                textTransform: 'uppercase',
                letterSpacing: 0.5,
                gap: 16,
              }}>
                <span>Salle</span>
                <span>Date de début</span>
                <span>Date de fin</span>
                <span>Statut</span>
              </div>

              {/* Lignes */}
              {bookings.map((booking, index) => (
                <BookingRow
                  key={booking.id}
                  booking={booking}
                  isLast={index === bookings.length - 1}
                />
              ))}
            </div>

            {/* Pagination */}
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

      </main>
    </div>
  )
}

// ── Sous-composant : ligne de réservation ─────────────────────────────────────

function BookingRow({ booking, isLast }) {
  const past = isPast(booking.endTime)

  return (
    <div style={{
      display: 'grid',
      gridTemplateColumns: '2fr 1.5fr 1.5fr 1fr',
      padding: '16px 24px',
      borderBottom: isLast ? 'none' : '1px solid var(--gray-100)',
      alignItems: 'center',
      gap: 16,
      background: past ? 'rgba(0,0,0,0.01)' : 'white',
      transition: 'background 0.1s',
    }}
    onMouseOver={e => e.currentTarget.style.background = 'var(--gray-50)'}
    onMouseOut={e => e.currentTarget.style.background = past ? 'rgba(0,0,0,0.01)' : 'white'}
    >
      {/* Salle */}
      <div>
        <div style={{
          fontWeight: 600,
          fontSize: 14,
          color: past ? 'var(--gray-500)' : 'var(--gray-800)',
          marginBottom: 2,
        }}>
          {booking.roomName}
        </div>
        <div style={{ fontSize: 12, color: 'var(--gray-400)' }}>
          {booking.roomNumber} · {booking.buildingName}
        </div>
        {booking.reason && (
          <div style={{
            fontSize: 11,
            color: 'var(--gray-400)',
            marginTop: 2,
            fontStyle: 'italic',
            overflow: 'hidden',
            textOverflow: 'ellipsis',
            whiteSpace: 'nowrap',
            maxWidth: 220,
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
      <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
        <BookingStatusBadge status={booking.status} />
        {past && booking.status === 'CONFIRMEE' && (
          <span style={{ fontSize: 10, color: 'var(--gray-400)', fontStyle: 'italic' }}>passée</span>
        )}
      </div>
    </div>
  )
}
