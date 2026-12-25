import { useState } from 'react'
import { createPortal } from 'react-dom'
import { bookingAPI } from '../services/api'

/** SC-125 — Modifier une demande EN_ATTENTE : créneau et motif. La salle ne change pas (D4). */

/** Valeur locale pour <input type="datetime-local"> (AAAA-MM-JJTHH:mm). */
function toInput(date) {
  const d = new Date(date)
  const pad = n => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`
}

/** Le serveur renvoie { message } ou, pour un champ invalide, { champ: message }. */
function errorMessage(err) {
  const data = err.response?.data
  if (data?.message) return data.message
  const first = data && typeof data === 'object' ? Object.values(data)[0] : null
  return typeof first === 'string' ? first : 'Impossible de modifier cette réservation.'
}

export default function EditBookingModal({ booking, onClose, onSaved }) {
  const [startTime, setStartTime] = useState(() => toInput(booking.startTime))
  const [endTime,   setEndTime]   = useState(() => toInput(booking.endTime))
  const [reason,    setReason]    = useState(booking.reason || '')
  const [error,     setError]     = useState('')
  const [busy,      setBusy]      = useState(false)

  const submit = async e => {
    e.preventDefault()
    if (startTime >= endTime) {
      setError('La fin doit être après le début.')
      return
    }
    setBusy(true)
    setError('')
    try {
      await bookingAPI.update(booking.id, {
        roomId: booking.roomId, startTime, endTime, reason: reason.trim() || null,
      })
      onSaved()
    } catch (err) {
      setError(errorMessage(err))
      setBusy(false)
    }
  }

  // Portal dans <body> : même raison que ReportProblemModal (effet verre des cartes)
  return createPortal(
    <div role="dialog" aria-modal="true" aria-label="Modifier la réservation"
      style={{
        position: 'fixed', inset: 0, zIndex: 10000, display: 'flex',
        justifyContent: 'center', alignItems: 'flex-start', overflowY: 'auto',
        background: 'rgba(4,8,20,0.65)', backdropFilter: 'blur(4px)', padding: 24,
      }}>
      <form onSubmit={submit} className="profile-card" style={{ width: '100%', maxWidth: 520, margin: 'auto', background: 'var(--glass-strong)' }}>
        <h3 style={{ fontSize: 18, fontWeight: 700, marginBottom: 4 }}>✏️ Modifier la réservation</h3>
        <p style={{ fontSize: 13, color: 'var(--gray-500)', marginBottom: 16 }}>
          Salle {booking.roomNumber} · {booking.buildingName}. Pour changer de salle, annulez la demande et faites-en une nouvelle.
        </p>

        <div className="form-group">
          <label htmlFor="edit-start">Date et heure de début</label>
          <input id="edit-start" type="datetime-local" required min={toInput(new Date())}
                 value={startTime} onChange={e => setStartTime(e.target.value)} />
        </div>
        <div className="form-group">
          <label htmlFor="edit-end">Date et heure de fin</label>
          <input id="edit-end" type="datetime-local" required min={startTime}
                 value={endTime} onChange={e => setEndTime(e.target.value)} />
        </div>
        <div className="form-group">
          <label htmlFor="edit-reason">Motif (facultatif)</label>
          <input id="edit-reason" type="text" maxLength={500}
                 value={reason} onChange={e => setReason(e.target.value)} />
        </div>

        {error && <div className="alert alert-error">{error}</div>}

        <div style={{ display: 'flex', gap: 8, justifyContent: 'flex-end' }}>
          <button type="button" className="btn btn-outline" style={{ width: 'auto', padding: '9px 18px' }} onClick={onClose} disabled={busy}>
            Fermer
          </button>
          <button type="submit" className="btn btn-primary" style={{ width: 'auto', padding: '9px 18px' }} disabled={busy}>
            {busy ? 'Enregistrement…' : 'Enregistrer'}
          </button>
        </div>
      </form>
    </div>,
    document.body
  )
}
