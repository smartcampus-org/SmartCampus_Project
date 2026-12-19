import { useState, useEffect, useCallback } from 'react'
import { Link } from 'react-router-dom'
import Navbar from '../components/Navbar'
import BookingStatusBadge from '../components/BookingStatusBadge'
import Pagination from '../components/Pagination'
import { bookingAPI } from '../services/api'

// ── Constantes ────────────────────────────────────────────────────────────────

const PAGE_SIZE = 10

// ── Helpers ───────────────────────────────────────────────────────────────────

function formatDateOnly(iso) {
  if (!iso) return '—'
  return new Date(iso).toLocaleDateString('fr-FR', {
    day: '2-digit', month: 'short', year: 'numeric',
  })
}

function formatTime(iso) {
  if (!iso) return ''
  return new Date(iso).toLocaleTimeString('fr-FR', { hour: '2-digit', minute: '2-digit' })
}

/** Durée entre deux ISO en heures/minutes lisibles */
function formatDuration(start, end) {
  if (!start || !end) return ''
  const mins = Math.round((new Date(end) - new Date(start)) / 60000)
  if (mins < 60) return `${mins} min`
  const h = Math.floor(mins / 60)
  const m = mins % 60
  return m === 0 ? `${h}h` : `${h}h${String(m).padStart(2, '0')}`
}

// ── Composant principal ───────────────────────────────────────────────────────

export default function HistoriqueReservations() {

  // État filtres
  const [fromDate, setFromDate] = useState('')
  const [toDate,   setToDate]   = useState('')
  const [roomName, setRoomName] = useState('')

  // État données
  const [bookings,   setBookings]   = useState([])
  const [page,       setPage]       = useState(0)
  const [totalPages, setTotalPages] = useState(0)
  const [totalItems, setTotalItems] = useState(0)
  const [loading,    setLoading]    = useState(true)
  const [error,      setError]      = useState(null)

  // ── Chargement ─────────────────────────────────────────────────────────────

  const load = useCallback(async (currentPage, filters) => {
    setLoading(true)
    setError(null)
    try {
      const params = {
        page: currentPage,
        size: PAGE_SIZE,
        sort: 'startTime,desc',
        ...(filters.fromDate ? { fromDate: `${filters.fromDate}T00:00:00` } : {}),
        ...(filters.toDate   ? { toDate:   `${filters.toDate}T23:59:59`   } : {}),
        ...(filters.roomName && filters.roomName.trim() ? { roomName: filters.roomName.trim() } : {}),
      }
      const res = await bookingAPI.getMyHistory(params)
      setBookings(res.data.content)
      setTotalPages(res.data.totalPages)
      setTotalItems(res.data.totalElements)
    } catch (err) {
      if (err.response?.status !== 401) {
        setError('Impossible de charger l\'historique. Veuillez réessayer.')
      }
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    load(page, { fromDate, toDate, roomName })
  }, [page, load]) // eslint-disable-line react-hooks/exhaustive-deps
  // Note : on ne déclenche pas au changement de filtre — l'utilisateur soumet avec le bouton

  // ── Handlers ───────────────────────────────────────────────────────────────

  const handleFilter = (e) => {
    e.preventDefault()
    setPage(0)
    load(0, { fromDate, toDate, roomName })
  }

  const handleReset = () => {
    setFromDate('')
    setToDate('')
    setRoomName('')
    setPage(0)
    load(0, { fromDate: '', toDate: '', roomName: '' })
  }

  const handlePageChange = (newPage) => {
    setPage(newPage)
    load(newPage, { fromDate, toDate, roomName })
    window.scrollTo({ top: 0, behavior: 'smooth' })
  }

  const hasActiveFilter = fromDate || toDate || roomName.trim()

  // ── Rendu ──────────────────────────────────────────────────────────────────

  return (
    <div style={{ minHeight: '100vh', background: 'rgba(56,189,248,.16)' }}>
      <Navbar />

      <main className="dashboard">

        {/* ── En-tête ──────────────────────────────────────────────────────── */}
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
              🗂️ Historique des réservations
            </h1>
            <p style={{ opacity: 0.85, marginTop: 6, fontSize: 15 }}>
              Toutes vos réservations passées et terminées.
            </p>
          </div>
          <div style={{ display: 'flex', gap: 12, alignItems: 'center', flexWrap: 'wrap' }}>
            {!loading && (
              <div style={{
                background: 'rgba(255,255,255,0.15)',
                borderRadius: 12,
                padding: '12px 20px',
                textAlign: 'center',
              }}>
                <div style={{ fontSize: 28, fontWeight: 800 }}>{totalItems}</div>
                <div style={{ fontSize: 12, opacity: 0.9 }}>
                  réservation{totalItems !== 1 ? 's' : ''} terminée{totalItems !== 1 ? 's' : ''}
                </div>
              </div>
            )}
            <Link to="/mes-reservations" style={{ textDecoration: 'none' }}>
              <button className="btn btn-outline" style={{
                width: 'auto', padding: '9px 18px', fontSize: 13,
                background: 'rgba(255,255,255,0.15)', color: 'white',
                borderColor: 'rgba(255,255,255,0.4)',
              }}>
                📅 Mes réservations actives
              </button>
            </Link>
          </div>
        </div>

        {/* ── Filtres ───────────────────────────────────────────────────────── */}
        <form onSubmit={handleFilter}>
          <div className="profile-card" style={{ marginBottom: 24, padding: '16px 24px' }}>
            <div style={{ display: 'flex', alignItems: 'flex-end', gap: 12, flexWrap: 'wrap' }}>

              <div className="form-group" style={{ marginBottom: 0, minWidth: 160 }}>
                <label style={{ fontSize: 12 }}>Date de début (depuis)</label>
                <input
                  type="date"
                  value={fromDate}
                  onChange={e => setFromDate(e.target.value)}
                />
              </div>

              <div className="form-group" style={{ marginBottom: 0, minWidth: 160 }}>
                <label style={{ fontSize: 12 }}>Date de début (jusqu'à)</label>
                <input
                  type="date"
                  value={toDate}
                  min={fromDate || undefined}
                  onChange={e => setToDate(e.target.value)}
                />
              </div>

              <div className="form-group" style={{ marginBottom: 0, minWidth: 180 }}>
                <label style={{ fontSize: 12 }}>Salle (nom ou numéro)</label>
                <input
                  type="text"
                  placeholder="ex : A201, Labo..."
                  value={roomName}
                  onChange={e => setRoomName(e.target.value)}
                />
              </div>

              <button
                type="submit"
                className="btn btn-primary"
                style={{ width: 'auto', padding: '10px 20px', fontSize: 14, alignSelf: 'flex-end' }}
              >
                🔍 Filtrer
              </button>

              {hasActiveFilter && (
                <button
                  type="button"
                  className="btn btn-outline"
                  style={{ width: 'auto', padding: '10px 16px', fontSize: 13, alignSelf: 'flex-end' }}
                  onClick={handleReset}
                >
                  ✕ Réinitialiser
                </button>
              )}
            </div>
          </div>
        </form>

        {/* ── Résultats ─────────────────────────────────────────────────────── */}

        {loading && (
          <div style={{ textAlign: 'center', padding: '60px 0', color: 'var(--gray-400)' }}>
            <div className="spinner" style={{
              borderTopColor: 'var(--primary)', borderColor: 'var(--gray-200)',
              width: 36, height: 36, margin: '0 auto',
            }} />
            <p style={{ marginTop: 16 }}>Chargement de l'historique...</p>
          </div>
        )}

        {!loading && error && (
          <div className="alert alert-error" style={{ marginBottom: 24 }}>
            {error}
            <button
              onClick={() => load(page, { fromDate, toDate, roomName })}
              style={{ marginLeft: 12, fontWeight: 600, background: 'none', border: 'none', cursor: 'pointer', color: 'inherit', textDecoration: 'underline' }}
            >
              Réessayer
            </button>
          </div>
        )}

        {!loading && !error && bookings.length === 0 && (
          <div className="profile-card" style={{ textAlign: 'center', padding: '56px 32px' }}>
            <div style={{ fontSize: 48, marginBottom: 16 }}>🗂️</div>
            <h3 style={{ color: 'var(--gray-700)', marginBottom: 8 }}>
              {hasActiveFilter
                ? 'Aucune réservation ne correspond à ces filtres'
                : 'Aucune réservation passée'}
            </h3>
            <p style={{ color: 'var(--gray-500)', fontSize: 14 }}>
              {hasActiveFilter
                ? 'Modifiez ou réinitialisez les filtres pour voir plus de résultats.'
                : 'Vos réservations terminées apparaîtront ici.'}
            </p>
            {hasActiveFilter && (
              <button
                className="btn btn-outline"
                style={{ marginTop: 20, width: 'auto', padding: '10px 24px' }}
                onClick={handleReset}
              >
                Voir tout l'historique
              </button>
            )}
          </div>
        )}

        {!loading && !error && bookings.length > 0 && (
          <>
            <div className="profile-card" style={{ padding: 0, overflow: 'hidden', marginBottom: 24 }}>

              {/* En-tête tableau */}
              <div style={{
                display: 'grid',
                gridTemplateColumns: '2fr 1.4fr 1.4fr 80px 1fr',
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
                <span>Durée</span>
                <span>Statut</span>
              </div>

              {bookings.map((b, index) => (
                <HistoryRow key={b.id} booking={b} isLast={index === bookings.length - 1} />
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

      </main>
    </div>
  )
}

// ── Sous-composant ligne ──────────────────────────────────────────────────────

function HistoryRow({ booking: b, isLast }) {
  return (
    <div style={{
      display: 'grid',
      gridTemplateColumns: '2fr 1.4fr 1.4fr 80px 1fr',
      padding: '14px 24px',
      borderBottom: isLast ? 'none' : '1px solid var(--gray-100)',
      alignItems: 'center',
      gap: 12,
      background: 'rgba(0,0,0,0.01)',
      transition: 'background 0.1s',
    }}
    onMouseOver={e => e.currentTarget.style.background = 'var(--gray-50)'}
    onMouseOut={e => e.currentTarget.style.background = 'rgba(0,0,0,0.01)'}
    >
      {/* Salle */}
      <div>
        <div style={{ fontWeight: 600, fontSize: 14, color: 'var(--gray-700)', marginBottom: 2 }}>
          {b.roomName}
        </div>
        <div style={{ fontSize: 12, color: 'var(--gray-400)' }}>
          {b.roomNumber} · {b.buildingName}
        </div>
        {b.reason && (
          <div style={{
            fontSize: 11, color: 'var(--gray-400)', marginTop: 2,
            fontStyle: 'italic', overflow: 'hidden', textOverflow: 'ellipsis',
            whiteSpace: 'nowrap', maxWidth: 200,
          }}>
            {b.reason}
          </div>
        )}
      </div>

      {/* Date début */}
      <div>
        <div style={{ fontSize: 13, fontWeight: 500, color: 'var(--gray-600)' }}>
          {formatDateOnly(b.startTime)}
        </div>
        <div style={{ fontSize: 12, color: 'var(--gray-400)' }}>{formatTime(b.startTime)}</div>
      </div>

      {/* Date fin */}
      <div>
        <div style={{ fontSize: 13, fontWeight: 500, color: 'var(--gray-600)' }}>
          {formatDateOnly(b.endTime)}
        </div>
        <div style={{ fontSize: 12, color: 'var(--gray-400)' }}>{formatTime(b.endTime)}</div>
      </div>

      {/* Durée */}
      <div style={{ fontSize: 13, color: 'var(--gray-500)', fontWeight: 500 }}>
        {formatDuration(b.startTime, b.endTime)}
      </div>

      {/* Statut */}
      <BookingStatusBadge status={b.status} size="sm" />
    </div>
  )
}
