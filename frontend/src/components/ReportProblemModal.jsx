import { useEffect, useState } from 'react'
import { createPortal } from 'react-dom'
import { equipmentAPI, reportAPI } from '../services/api'
import { REPORT_CATEGORIES } from '../utils/labels'

/**
 * Sprint 4 — SIGNAL — Formulaire « Signaler un problème » (Étudiant, Professeur).
 * Props : room ({ id, roomNumber }), onClose(), onCreated(report)
 */
export default function ReportProblemModal({ room, onClose, onCreated }) {
  const [category,    setCategory]    = useState('EQUIPEMENT')
  const [description, setDescription] = useState('')
  const [busy,        setBusy]        = useState(false)
  const [error,       setError]       = useState(null)
  // RM-REP-07 — équipement précis de la salle (facultatif)
  const [equipments,  setEquipments]  = useState([])
  const [equipmentId, setEquipmentId] = useState('')

  useEffect(() => {
    equipmentAPI.findByRoom(room.id)
      .then(r => setEquipments(r.data || []))
      .catch(() => setEquipments([]))
  }, [room.id])

  const submit = async (e) => {
    e.preventDefault()
    setError(null)
    if (description.trim().length < 10) {
      setError('Décrivez le problème en au moins 10 caractères.')
      return
    }
    setBusy(true)
    try {
      const r = await reportAPI.create({
        roomId: room.id, category, description: description.trim(),
        equipmentId: equipmentId ? Number(equipmentId) : null,
      })
      onCreated?.(r.data)
    } catch (err) {
      const data = err.response?.data
      setError(data?.message || data?.description || 'Signalement impossible.')
    } finally {
      setBusy(false)
    }
  }

  // Rendu via un portal dans <body> : sinon la modale hérite du contexte
  // d'empilement de la carte « verre » parente (backdrop-filter) et passe
  // derrière la navbar et les autres cartes.
  return createPortal(
    <div role="dialog" aria-modal="true"
      onClick={e => { if (e.target === e.currentTarget && !busy) onClose?.() }}
      style={{
        position: 'fixed', inset: 0, zIndex: 10000, display: 'flex',
        justifyContent: 'center', alignItems: 'flex-start', overflowY: 'auto',
        background: 'rgba(4,8,20,0.65)', backdropFilter: 'blur(4px)', padding: 24,
      }}>
      <form onSubmit={submit} className="profile-card" style={{ width: '100%', maxWidth: 520, margin: 'auto', background: 'var(--glass-strong)' }}>
        <h3 style={{ fontSize: 18, fontWeight: 700, marginBottom: 4 }}>⚠️ Signaler un problème</h3>
        <p style={{ fontSize: 13, color: 'var(--gray-500)', marginBottom: 16 }}>
          Salle {room.roomNumber}. Le Personnel sera prévenu et vous serez notifié de l'avancement.
        </p>

        <div className="form-group">
          <label>Catégorie</label>
          <select value={category} onChange={e => setCategory(e.target.value)}>
            {Object.entries(REPORT_CATEGORIES).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
          </select>
        </div>
        {equipments.length > 0 && (
          <div className="form-group">
            <label>Équipement concerné (facultatif)</label>
            <select value={equipmentId} onChange={e => setEquipmentId(e.target.value)}>
              <option value="">Toute la salle / autre</option>
              {equipments.map(eq => (
                <option key={eq.id} value={eq.id}>
                  {eq.name}{eq.functional ? '' : ' (déjà hors service)'}
                </option>
              ))}
            </select>
          </div>
        )}
        <div className="form-group">
          <label>Description</label>
          <textarea rows={4} maxLength={1000} value={description} onChange={e => setDescription(e.target.value)}
                    placeholder="ex : le vidéoprojecteur ne s'allume plus, le câble HDMI est abîmé"
                    style={{ width: '100%', padding: 10, borderRadius: 8, border: '1px solid var(--gray-300)', fontFamily: 'inherit', fontSize: 14 }} />
          <div style={{ fontSize: 11, color: 'var(--gray-400)', textAlign: 'right' }}>{description.length} / 1000</div>
        </div>

        {error && <div className="alert alert-error">{error}</div>}

        <div style={{ display: 'flex', gap: 8, justifyContent: 'flex-end' }}>
          <button type="button" className="btn btn-outline" style={{ width: 'auto', padding: '9px 18px' }} onClick={onClose} disabled={busy}>
            Annuler
          </button>
          <button type="submit" className="btn btn-primary" style={{ width: 'auto', padding: '9px 18px' }} disabled={busy}>
            {busy ? 'Envoi…' : 'Envoyer le signalement'}
          </button>
        </div>
      </form>
    </div>,
    document.body
  )
}
