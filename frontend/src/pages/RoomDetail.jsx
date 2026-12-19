import { useState, useEffect, useCallback, useRef } from 'react'
import { useParams, useNavigate, Link } from 'react-router-dom'
import Navbar from '../components/Navbar'
import ReportProblemModal from '../components/ReportProblemModal'
import { roomAPI, equipmentAPI, bookingAPI } from '../services/api'

// ── Helpers ──────────────────────────────────────────────────────────────────

/** Formate un LocalDateTime en valeur compatible <input type="datetime-local"> */
function toDatetimeLocal(dt) {
  if (!dt) return ''
  const d = new Date(dt)
  const pad = n => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`
}

/**
 * Valeur minimale pour un datetime-local : prochaine heure pleine après {hoursAhead} h.
 * D5 — un étudiant doit demander au moins 4 h avant le début.
 */
function minDatetimeLocal(hoursAhead = 0) {
  const d = new Date()
  d.setHours(d.getHours() + hoursAhead)
  d.setMinutes(0, 0, 0)
  d.setHours(d.getHours() + 1)
  return toDatetimeLocal(d)
}

const STATUS_LABELS = {
  DISPONIBLE:     { label: 'Disponible',    color: 'rgba(74,222,128,.16)', text: '#86EFAC' },
  OCCUPEE:        { label: 'Occupée',       color: 'rgba(251,191,36,.16)', text: '#FCD34D' },
  EN_MAINTENANCE: { label: 'Maintenance',   color: 'rgba(248,113,113,.16)', text: '#FCA5A5' },
  DESACTIVEE:     { label: 'Désactivée',    color: 'rgba(255,255,255,.06)', text: '#AAB5C8' },
}

// D1 — OCCUPEE est calculé à partir des réservations : il ne se choisit jamais à la main
const EDITABLE_STATUSES = ['DISPONIBLE', 'EN_MAINTENANCE', 'DESACTIVEE']
// D7 — seuls l'Étudiant, le Professeur et le Personnel réservent
const BOOKING_ROLES = ['ETUDIANT', 'PROFESSEUR', 'PERSONNEL']

export default function RoomDetail() {
  const { id } = useParams()
  const navigate = useNavigate()
  const user = (() => { try { return JSON.parse(localStorage.getItem('user')) } catch { return null } })()
  // D7 — le catalogue est géré par le Personnel uniquement
  const isAdmin = user?.role === 'PERSONNEL'
  const canBook = BOOKING_ROLES.includes(user?.role)
  const isStudent = user?.role === 'ETUDIANT'
  // Sprint 4 — SIGNAL : Étudiant et Professeur signalent un problème
  const canReport = user?.role === 'ETUDIANT' || user?.role === 'PROFESSEUR'
  const [showReport, setShowReport] = useState(false)
  const [reportMsg,  setReportMsg]  = useState(null)

  const [room,    setRoom]    = useState(null)
  const [history, setHistory] = useState([])
  const [loading, setLoading] = useState(true)
  const [error,   setError]   = useState('')

  // Changement de statut
  const [showStatus, setShowStatus] = useState(false)
  const [statusForm, setStatusForm] = useState({ newStatus: '', reason: '' })
  const [statusMsg,  setStatusMsg]  = useState('')

  // Équipements
  const [showEqForm,  setShowEqForm]  = useState(false)
  const [eqForm,      setEqForm]      = useState({ name: '', type: '', quantity: 1, functional: true, notes: '' })
  const [eqEditId,    setEqEditId]    = useState(null)
  const [eqMsg,       setEqMsg]       = useState('')

  // Réservation (SC-123 / SC-127)
  const minDt = minDatetimeLocal(isStudent ? 4 : 0)
  const [showBooking,     setShowBooking]     = useState(false)
  const [bookingForm,     setBookingForm]     = useState({ startTime: '', endTime: '', reason: '' })
  const [bookingMsg,      setBookingMsg]      = useState('')
  const [bookingOk,       setBookingOk]       = useState(false)
  const [bookingLoading,  setBookingLoading]  = useState(false)
  // SC-127 — disponibilité du créneau (vérification en temps réel)
  const [slotStatus,      setSlotStatus]      = useState(null) // null | 'checking' | 'available' | 'conflict'
  const [slotMessage,     setSlotMessage]     = useState('')
  const debounceRef = useRef(null)
  // D2 — liste d'attente proposée quand le créneau est pris
  const [waitlistOk,      setWaitlistOk]      = useState(false)

  useEffect(() => { load() }, [id])

  const load = async () => {
    setLoading(true)
    setError('')
    try {
      const [rRoom, rHist] = await Promise.all([
        roomAPI.findById(id),
        roomAPI.statusHistory(id, { page: 0, size: 10 })
      ])
      setRoom(rRoom.data)
      setHistory(rHist.data.content)
    } catch (err) {
      setError(err.response?.data?.message || 'Salle introuvable.')
    } finally {
      setLoading(false)
    }
  }

  const handleStatusChange = async e => {
    e.preventDefault()
    setStatusMsg('')
    try {
      try {
        await roomAPI.changeStatus(id, statusForm)
      } catch (err) {
        // D1 — réservations futures : le Personnel doit confirmer leur annulation
        if (err.response?.status === 409 && err.response?.data?.confirmationRequired) {
          if (!window.confirm(err.response.data.message)) {
            setStatusMsg('Erreur : changement de statut abandonné.')
            return
          }
          await roomAPI.changeStatus(id, { ...statusForm, confirmCancellation: true })
        } else {
          throw err
        }
      }
      setStatusMsg('Statut mis à jour avec succès.')
      setShowStatus(false)
      setStatusForm({ newStatus: '', reason: '' })
      load()
      setTimeout(() => setStatusMsg(''), 3000)
    } catch (err) {
      setStatusMsg('Erreur : ' + (err.response?.data?.message || 'impossible'))
    }
  }

  const handleEqSubmit = async e => {
    e.preventDefault()
    setEqMsg('')
    try {
      if (eqEditId) {
        await equipmentAPI.update(id, eqEditId, eqForm)
        setEqMsg('Équipement modifié.')
      } else {
        await equipmentAPI.create(id, eqForm)
        setEqMsg('Équipement ajouté.')
      }
      setShowEqForm(false)
      setEqEditId(null)
      setEqForm({ name: '', type: '', quantity: 1, functional: true, notes: '' })
      load()
      setTimeout(() => setEqMsg(''), 3000)
    } catch (err) {
      setEqMsg('Erreur : ' + (err.response?.data?.message || 'impossible'))
    }
  }

  const handleEqDelete = async (eqId, name) => {
    if (!window.confirm(`Supprimer l'équipement « ${name} » ?`)) return
    try {
      await equipmentAPI.remove(id, eqId)
      setEqMsg('Équipement supprimé.')
      load()
      setTimeout(() => setEqMsg(''), 3000)
    } catch (err) {
      setEqMsg('Erreur : ' + (err.response?.data?.message || 'impossible'))
    }
  }

  const startEditEq = eq => {
    setEqEditId(eq.id)
    setEqForm({ name: eq.name, type: eq.type, quantity: eq.quantity, functional: eq.functional, notes: eq.notes || '' })
    setShowEqForm(true)
  }

  // ── Réservation (SC-123) ─────────────────────────────────────────────────

  /** SC-127 — Vérifie la disponibilité avec debounce 600ms après saisie des dates */
  const checkSlotAvailability = useCallback((startTime, endTime) => {
    setSlotStatus(null)
    setSlotMessage('')
    if (!startTime || !endTime) return
    if (startTime >= endTime) return

    clearTimeout(debounceRef.current)
    setSlotStatus('checking')
    debounceRef.current = setTimeout(async () => {
      try {
        const res = await bookingAPI.checkAvailability(
          parseInt(id),
          startTime,
          endTime
        )
        setSlotStatus(res.data.available ? 'available' : 'conflict')
        setSlotMessage(res.data.message)
      } catch {
        setSlotStatus(null)
        setSlotMessage('')
      }
    }, 600)
  }, [id])

  const handleBookingSubmit = async e => {
    e.preventDefault()
    setBookingMsg('')
    setBookingOk(false)
    setBookingLoading(true)
    try {
      const res = await bookingAPI.create({
        roomId:    parseInt(id),
        startTime: bookingForm.startTime,
        endTime:   bookingForm.endTime,
        reason:    bookingForm.reason || undefined,
      })
      setBookingOk(true)
      // D3 — Étudiant : en attente de validation ; Professeur / Personnel : confirmée
      setBookingMsg(res.data.status === 'CONFIRMEE'
        ? 'Réservation confirmée !'
        : `Demande envoyée : elle attend la validation du Personnel (expire le ${new Date(res.data.expiresAt).toLocaleString('fr-FR')}).`)
      setBookingForm({ startTime: '', endTime: '', reason: '' })
      setSlotStatus(null)
      setShowBooking(false)
      load()
      setTimeout(() => { setBookingMsg(''); setBookingOk(false) }, 6000)
    } catch (err) {
      setBookingOk(false)
      setBookingMsg(err.response?.data?.message || 'Une erreur est survenue.')
    } finally {
      setBookingLoading(false)
    }
  }

  /** D2 — s'inscrire sur la liste d'attente du créneau saisi */
  const handleJoinWaitlist = async () => {
    setBookingMsg('')
    setBookingLoading(true)
    try {
      const res = await bookingAPI.joinWaitlist({
        roomId:    parseInt(id),
        startTime: bookingForm.startTime,
        endTime:   bookingForm.endTime,
        reason:    bookingForm.reason || undefined,
      })
      setWaitlistOk(true)
      setBookingOk(true)
      setBookingMsg(`Vous êtes sur la liste d'attente${res.data.position ? ` (rang ${res.data.position})` : ''}. Vous serez prévenu par e-mail si le créneau se libère.`)
    } catch (err) {
      setBookingOk(false)
      setBookingMsg(err.response?.data?.message || "Inscription sur la liste d'attente impossible.")
    } finally {
      setBookingLoading(false)
    }
  }

  if (loading) return (
    <div style={{ minHeight: '100vh', background: 'rgba(56,189,248,.16)' }}>
      <Navbar />
      <div style={{ textAlign: 'center', padding: 80 }}>
        <div className="spinner" style={{ borderTopColor: 'var(--primary)', borderColor: 'var(--gray-200)', width: 36, height: 36 }} />
      </div>
    </div>
  )

  if (error) return (
    <div style={{ minHeight: '100vh', background: 'rgba(56,189,248,.16)' }}>
      <Navbar />
      <div className="dashboard">
        <div className="alert alert-error">{error}</div>
        <Link to="/rooms"><button className="btn btn-outline" style={{ width: 'auto', padding: '10px 20px' }}>← Retour</button></Link>
      </div>
    </div>
  )

  const st = STATUS_LABELS[room.status] || { label: room.status, color: 'rgba(255,255,255,.06)', text: '#7DD3FC' }

  return (
    <div style={{ minHeight: '100vh', background: 'rgba(56,189,248,.16)' }}>
      <Navbar />
      <main className="dashboard" style={{ maxWidth: 900 }}>

        {/* Navigation */}
        <div style={{ marginBottom: 20 }}>
          <Link to="/rooms" style={{ color: 'var(--primary)', fontSize: 14, textDecoration: 'none' }}>
            ← Retour au catalogue
          </Link>
        </div>

        {/* En-tête salle */}
        <div className="profile-card" style={{ marginBottom: 20 }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', flexWrap: 'wrap', gap: 12 }}>
            <div>
              <h1 style={{ fontSize: 24, fontWeight: 700 }}>
                {room.roomNumber} {room.name && `— ${room.name}`}
              </h1>
              <p style={{ color: 'var(--gray-400)', marginTop: 4 }}>
                🏢 {room.building?.name} · Étage {room.floor} · {room.capacity} places
              </p>
            </div>
            <span style={{ background: st.color, color: st.text, padding: '6px 16px', borderRadius: 20, fontWeight: 700, fontSize: 14 }}>
              {st.label}
            </span>
          </div>

          {room.description && (
            <p style={{ marginTop: 16, color: 'var(--gray-600)', fontSize: 14, borderTop: '1px solid var(--gray-200)', paddingTop: 16 }}>
              {room.description}
            </p>
          )}

          {canReport && (
            <div style={{ marginTop: 16 }}>
              <button className="btn btn-outline" style={{ width: 'auto', padding: '9px 18px', fontSize: 14 }}
                      onClick={() => { setReportMsg(null); setShowReport(true) }}>
                ⚠️ Signaler un problème
              </button>
              {reportMsg && (
                <div className="alert alert-success" style={{ marginTop: 12, marginBottom: 0 }}>
                  {reportMsg} <Link to="/mes-signalements">Suivre mes signalements</Link>
                </div>
              )}
            </div>
          )}
          {showReport && (
            <ReportProblemModal
              room={room}
              onClose={() => setShowReport(false)}
              onCreated={() => { setShowReport(false); setReportMsg('Merci, votre signalement a été transmis au Personnel.') }}
            />
          )}

          {isAdmin && (
            <div style={{ display: 'flex', gap: 10, marginTop: 20, flexWrap: 'wrap' }}>
              <Link to={`/rooms/${id}/edit`}>
                <button className="btn btn-outline" style={{ width: 'auto', padding: '9px 18px', fontSize: 14 }}>✏️ Modifier</button>
              </Link>
              <button
                className="btn btn-outline"
                style={{ width: 'auto', padding: '9px 18px', fontSize: 14 }}
                onClick={() => setShowStatus(!showStatus)}
              >
                🔄 Changer le statut
              </button>
            </div>
          )}

          {/* Formulaire changement statut */}
          {showStatus && (
            <form onSubmit={handleStatusChange} style={{ marginTop: 16, padding: 16, background: 'var(--gray-100)', borderRadius: 8 }}>
              <h4 style={{ marginBottom: 12, fontSize: 15 }}>Changer le statut</h4>
              <div style={{ display: 'grid', gridTemplateColumns: '1fr 2fr', gap: 12, marginBottom: 12 }}>
                <div className="form-group" style={{ marginBottom: 0 }}>
                  <label>Nouveau statut</label>
                  <select value={statusForm.newStatus} onChange={e => setStatusForm({ ...statusForm, newStatus: e.target.value })} required>
                    <option value="">— Choisir —</option>
                    {EDITABLE_STATUSES.filter(s => s !== room.status).map(s => (
                      <option key={s} value={s}>{STATUS_LABELS[s]?.label || s}</option>
                    ))}
                  </select>
                </div>
                <div className="form-group" style={{ marginBottom: 0 }}>
                  <label>Raison (optionnel)</label>
                  <input
                    placeholder="ex: Travaux de rénovation"
                    value={statusForm.reason}
                    onChange={e => setStatusForm({ ...statusForm, reason: e.target.value })}
                  />
                </div>
              </div>
              <div style={{ display: 'flex', gap: 8 }}>
                <button type="submit" className="btn btn-primary" style={{ width: 'auto', padding: '9px 18px', fontSize: 14 }}>Confirmer</button>
                <button type="button" className="btn btn-outline" style={{ width: 'auto', padding: '9px 18px', fontSize: 14 }} onClick={() => setShowStatus(false)}>Annuler</button>
              </div>
            </form>
          )}
          {statusMsg && <div className={`alert ${statusMsg.startsWith('Erreur') ? 'alert-error' : 'alert-success'}`} style={{ marginTop: 12, marginBottom: 0 }}>{statusMsg}</div>}
        </div>

        {/* D10 — salle en maintenance : visible mais non réservable */}
        {canBook && room.status === 'EN_MAINTENANCE' && (
          <div className="alert alert-error" style={{ marginBottom: 20 }}>
            🔧 Cette salle est en maintenance : elle ne peut pas être réservée pour le moment.
          </div>
        )}

        {/* ── Réservation (SC-123) ── salle en service, occupée ou non (D1) ── */}
        {canBook && (room.status === 'DISPONIBLE' || room.status === 'OCCUPEE') && (
          <div className="profile-card" style={{ marginBottom: 20 }}>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: showBooking ? 16 : 0, borderBottom: showBooking ? '1px solid var(--gray-200)' : 'none', paddingBottom: showBooking ? 12 : 0 }}>
              <div>
                <h2 style={{ margin: 0, border: 'none', padding: 0 }}>📅 Réserver cette salle</h2>
                {!showBooking && (
                  <p style={{ margin: '4px 0 0', fontSize: 13, color: 'var(--gray-500)' }}>
                    {isStudent
                      ? 'Choisissez un créneau au moins 4 h à l\'avance. Votre demande sera validée par le Personnel.'
                      : 'Choisissez un créneau : votre réservation sera confirmée directement.'}
                  </p>
                )}
              </div>
              <button
                className={showBooking ? 'btn btn-outline' : 'btn btn-primary'}
                style={{ width: 'auto', padding: '9px 18px', fontSize: 14 }}
                onClick={() => { setShowBooking(!showBooking); setBookingMsg(''); setBookingOk(false); setWaitlistOk(false) }}
              >
                {showBooking ? 'Annuler' : '+ Réserver'}
              </button>
            </div>

            {bookingMsg && (
              <div className={`alert ${bookingOk ? 'alert-success' : 'alert-error'}`} style={{ marginBottom: showBooking ? 12 : 0, marginTop: showBooking ? 0 : 12 }}>
                {bookingMsg}
              </div>
            )}

            {showBooking && (
              <form onSubmit={handleBookingSubmit}>
                <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 12, marginBottom: 12 }}>
                  <div className="form-group" style={{ marginBottom: 0 }}>
                    <label>Date et heure de début <span style={{ color: 'var(--error)' }}>*</span></label>
                    <input
                      type="datetime-local"
                      min={minDt}
                      value={bookingForm.startTime}
                      onChange={e => {
                        const v = e.target.value
                        setBookingForm(f => ({ ...f, startTime: v }))
                        setWaitlistOk(false)
                        checkSlotAvailability(v, bookingForm.endTime)
                      }}
                      required
                    />
                  </div>
                  <div className="form-group" style={{ marginBottom: 0 }}>
                    <label>Date et heure de fin <span style={{ color: 'var(--error)' }}>*</span></label>
                    <input
                      type="datetime-local"
                      min={bookingForm.startTime || minDt}
                      value={bookingForm.endTime}
                      onChange={e => {
                        const v = e.target.value
                        setBookingForm(f => ({ ...f, endTime: v }))
                        setWaitlistOk(false)
                        checkSlotAvailability(bookingForm.startTime, v)
                      }}
                      required
                    />
                  </div>
                </div>

                {/* SC-127 — Indicateur de disponibilité du créneau */}
                {slotStatus && (
                  <div style={{
                    display: 'flex',
                    alignItems: 'center',
                    gap: 8,
                    padding: '8px 14px',
                    borderRadius: 8,
                    marginBottom: 12,
                    fontSize: 13,
                    fontWeight: 600,
                    background: slotStatus === 'available' ? 'rgba(74,222,128,.16)'
                              : slotStatus === 'conflict'  ? 'rgba(248,113,113,.16)'
                              : 'rgba(56,189,248,.16)',
                    color:      slotStatus === 'available' ? '#86EFAC'
                              : slotStatus === 'conflict'  ? '#FCA5A5'
                              : 'var(--gray-500)',
                    border: `1px solid ${
                              slotStatus === 'available' ? '#6ee7b7'
                            : slotStatus === 'conflict'  ? '#fca5a5'
                            : 'var(--gray-200)'}`,
                  }}>
                    <span style={{ fontSize: 16 }}>
                      {slotStatus === 'available' ? '✅'
                     : slotStatus === 'conflict'  ? '⚠️'
                     : '⏳'}
                    </span>
                    {slotStatus === 'checking' ? 'Vérification en cours...' : slotMessage}
                  </div>
                )}

                {/* D2 — créneau pris : proposer la liste d'attente */}
                {slotStatus === 'conflict' && !waitlistOk && (
                  <div style={{ marginBottom: 12 }}>
                    <button type="button" className="btn btn-outline" disabled={bookingLoading}
                            style={{ width: 'auto', padding: '8px 16px', fontSize: 13 }}
                            onClick={handleJoinWaitlist}>
                      ⏳ M'inscrire sur la liste d'attente de ce créneau
                    </button>
                    <div style={{ fontSize: 12, color: 'var(--gray-500)', marginTop: 4 }}>
                      Si le créneau se libère, il est attribué d'abord aux professeurs, puis aux étudiants, dans l'ordre d'inscription.
                    </div>
                  </div>
                )}

                <div className="form-group" style={{ marginBottom: 16 }}>
                  <label>Motif (optionnel)</label>
                  <input
                    placeholder="ex : Révision algorithmique, Réunion de projet..."
                    value={bookingForm.reason}
                    onChange={e => setBookingForm({ ...bookingForm, reason: e.target.value })}
                    maxLength={500}
                  />
                </div>
                <div style={{ display: 'flex', gap: 8, alignItems: 'center' }}>
                  <button
                    type="submit"
                    className="btn btn-primary"
                    style={{ width: 'auto', padding: '9px 22px', fontSize: 14 }}
                    disabled={bookingLoading || slotStatus === 'conflict' || slotStatus === 'checking'}
                  >
                    {bookingLoading ? '⏳ Envoi...' : '✅ Confirmer la réservation'}
                  </button>
                  <span style={{ fontSize: 12, color: 'var(--gray-400)' }}>
                    {isStudent
                      ? <>La demande sera créée avec le statut <strong>En attente</strong> de validation.</>
                      : <>La réservation sera <strong>confirmée</strong> directement.</>}
                  </span>
                </div>
              </form>
            )}
          </div>
        )}

        {/* Équipements */}
        <div className="profile-card" style={{ marginBottom: 20 }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 16, borderBottom: '1px solid var(--gray-200)', paddingBottom: 12 }}>
            <h2 style={{ margin: 0, border: 'none', padding: 0 }}>🖥️ Équipements ({room.equipments?.length || 0})</h2>
            {isAdmin && (
              <button
                className="btn btn-primary"
                style={{ width: 'auto', padding: '7px 14px', fontSize: 13 }}
                onClick={() => { setEqEditId(null); setEqForm({ name: '', type: '', quantity: 1, functional: true, notes: '' }); setShowEqForm(!showEqForm) }}
              >
                + Ajouter
              </button>
            )}
          </div>

          {eqMsg && <div className={`alert ${eqMsg.startsWith('Erreur') ? 'alert-error' : 'alert-success'}`} style={{ marginBottom: 12 }}>{eqMsg}</div>}

          {/* Formulaire équipement */}
          {showEqForm && (
            <form onSubmit={handleEqSubmit} style={{ marginBottom: 16, padding: 16, background: 'var(--gray-100)', borderRadius: 8 }}>
              <h4 style={{ marginBottom: 12, fontSize: 15 }}>{eqEditId ? 'Modifier l\'équipement' : 'Nouvel équipement'}</h4>
              <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(150px, 1fr))', gap: 10, marginBottom: 10 }}>
                <div className="form-group" style={{ marginBottom: 0 }}>
                  <label>Nom</label>
                  <input placeholder="ex: Projecteur" value={eqForm.name} onChange={e => setEqForm({ ...eqForm, name: e.target.value })} required />
                </div>
                <div className="form-group" style={{ marginBottom: 0 }}>
                  <label>Catégorie</label>
                  <input placeholder="MULTIMEDIA, MOBILIER..." value={eqForm.type} onChange={e => setEqForm({ ...eqForm, type: e.target.value })} required />
                </div>
                <div className="form-group" style={{ marginBottom: 0 }}>
                  <label>Quantité</label>
                  <input type="number" min="1" value={eqForm.quantity} onChange={e => setEqForm({ ...eqForm, quantity: parseInt(e.target.value) })} required />
                </div>
                <div className="form-group" style={{ marginBottom: 0 }}>
                  <label>État</label>
                  <select value={eqForm.functional} onChange={e => setEqForm({ ...eqForm, functional: e.target.value === 'true' })}>
                    <option value="true">Fonctionnel</option>
                    <option value="false">Hors service</option>
                  </select>
                </div>
              </div>
              <div className="form-group" style={{ marginBottom: 10 }}>
                <label>Notes (optionnel)</label>
                <input placeholder="Modèle, numéro de série..." value={eqForm.notes} onChange={e => setEqForm({ ...eqForm, notes: e.target.value })} />
              </div>
              <div style={{ display: 'flex', gap: 8 }}>
                <button type="submit" className="btn btn-primary" style={{ width: 'auto', padding: '9px 18px', fontSize: 14 }}>{eqEditId ? 'Modifier' : 'Ajouter'}</button>
                <button type="button" className="btn btn-outline" style={{ width: 'auto', padding: '9px 18px', fontSize: 14 }} onClick={() => { setShowEqForm(false); setEqEditId(null) }}>Annuler</button>
              </div>
            </form>
          )}

          {room.equipments?.length === 0 ? (
            <p style={{ color: 'var(--gray-400)', fontSize: 14, textAlign: 'center', padding: '20px 0' }}>Aucun équipement enregistré.</p>
          ) : (
            <div style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
              {room.equipments.map(eq => (
                <div key={eq.id} style={{ display: 'flex', alignItems: 'center', gap: 12, padding: '10px 14px', background: 'var(--gray-100)', borderRadius: 8 }}>
                  <span style={{ fontSize: 20 }}>🖥️</span>
                  <div style={{ flex: 1 }}>
                    <span style={{ fontWeight: 600, fontSize: 14 }}>{eq.name}</span>
                    <span style={{ fontSize: 12, color: 'var(--gray-400)', marginLeft: 8 }}>{eq.type}</span>
                    {eq.notes && <span style={{ fontSize: 12, color: 'var(--gray-400)', marginLeft: 8 }}>· {eq.notes}</span>}
                  </div>
                  <span style={{ fontSize: 13, color: 'var(--gray-600)' }}>x{eq.quantity}</span>
                  <span style={{ fontSize: 12, padding: '2px 10px', borderRadius: 20, background: eq.functional ? 'rgba(74,222,128,.16)' : 'rgba(248,113,113,.16)', color: eq.functional ? '#86EFAC' : '#FCA5A5', fontWeight: 600 }}>
                    {eq.functional ? 'OK' : 'HS'}
                  </span>
                  {isAdmin && (
                    <div style={{ display: 'flex', gap: 6 }}>
                      <button onClick={() => startEditEq(eq)} className="btn btn-outline" style={{ width: 'auto', padding: '4px 10px', fontSize: 12 }}>✏️</button>
                      <button onClick={() => handleEqDelete(eq.id, eq.name)} className="btn btn-danger" style={{ width: 'auto', padding: '4px 10px', fontSize: 12 }}>🗑️</button>
                    </div>
                  )}
                </div>
              ))}
            </div>
          )}
        </div>

        {/* Historique des statuts */}
        <div className="profile-card">
          <h2>📋 Historique des statuts</h2>
          {history.length === 0 ? (
            <p style={{ color: 'var(--gray-400)', fontSize: 14 }}>Aucun changement enregistré.</p>
          ) : (
            <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
              {history.map(h => {
                const oldSt = STATUS_LABELS[h.oldStatus]
                const newSt = STATUS_LABELS[h.newStatus]
                return (
                  <div key={h.id} style={{ display: 'flex', alignItems: 'center', gap: 12, padding: '10px 14px', background: 'var(--gray-100)', borderRadius: 8, flexWrap: 'wrap' }}>
                    <span style={{ fontSize: 13, color: 'var(--gray-400)', minWidth: 140 }}>
                      {new Date(h.changedAt).toLocaleString('fr-FR')}
                    </span>
                    {h.oldStatus && (
                      <span style={{ background: oldSt?.color, color: oldSt?.text, padding: '2px 10px', borderRadius: 20, fontSize: 12, fontWeight: 600 }}>{oldSt?.label || h.oldStatus}</span>
                    )}
                    <span style={{ color: 'var(--gray-400)' }}>→</span>
                    <span style={{ background: newSt?.color, color: newSt?.text, padding: '2px 10px', borderRadius: 20, fontSize: 12, fontWeight: 600 }}>{newSt?.label || h.newStatus}</span>
                    <span style={{ fontSize: 13, color: 'var(--gray-600)', flex: 1 }}>
                      par <strong>{h.changedBy}</strong>
                      {h.reason && <span style={{ color: 'var(--gray-400)' }}> · {h.reason}</span>}
                    </span>
                  </div>
                )
              })}
            </div>
          )}
        </div>

      </main>
    </div>
  )
}

