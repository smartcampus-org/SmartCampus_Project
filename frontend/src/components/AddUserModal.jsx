import { useEffect, useState } from 'react'
import { adminAPI, authAPI } from '../services/api'
import { ROLE_LABELS } from '../utils/labels'

/**
 * RM-AUTH-03 — Ajout d'un utilisateur par l'Administrateur (seule voie de création d'un compte).
 * L'Admin saisit le nom, l'e-mail et le rôle ; il ne choisit jamais le mot de passe (RM-ADM-02) :
 * l'utilisateur reçoit un lien d'activation (72 h) pour définir le sien.
 * Le rôle proposé suit le domaine de l'adresse (RM-AUTH-01) ; l'Admin peut le changer.
 */

/** Même règle que le serveur (EmailDomainPolicy) : rôle suggéré par l'adresse. */
function suggestRole(email, domains) {
  const lower = (email || '').trim().toLowerCase()
  const at = lower.lastIndexOf('@')
  if (at < 1) return null
  const local = lower.slice(0, at)
  const domain = lower.slice(at + 1)
  const base = domains[domain]
  if (!base) return null
  if (domain === 'smartcampus.ma') {
    if (local === 'admin') return 'ADMIN'
    if (local === 'personnel') return 'PERSONNEL'
    if (local === 'professeur') return 'PROFESSEUR'
  }
  if (base === 'PROFESSEUR' && local.startsWith('personnel.')) return 'PERSONNEL'
  return base
}

const EMPTY = { firstName: '', lastName: '', email: '', role: '' }

export default function AddUserModal({ isOpen, onClose, onCreated }) {
  const [form,     setForm]     = useState(EMPTY)
  const [roleTouched, setRoleTouched] = useState(false)
  const [domains,  setDomains]  = useState({})
  const [errors,   setErrors]   = useState({})
  const [message,  setMessage]  = useState(null)
  const [saving,   setSaving]   = useState(false)

  useEffect(() => {
    if (!isOpen) return
    setForm(EMPTY); setRoleTouched(false); setErrors({}); setMessage(null)
    authAPI.getEmailDomains()
      .then(r => setDomains(Object.fromEntries(r.data.map(d => [d.domain, d.role]))))
      .catch(() => setDomains({}))
  }, [isOpen])

  if (!isOpen) return null

  const suggested = suggestRole(form.email, domains)
  const domainKnown = !form.email.includes('@') || suggested !== null
  const role = roleTouched ? form.role : (suggested || '')

  const change = e => {
    const { name, value } = e.target
    if (name === 'role') setRoleTouched(true)
    setForm(f => ({ ...f, [name]: value }))
    setErrors(er => ({ ...er, [name]: undefined }))
    setMessage(null)
  }

  const submit = async e => {
    e.preventDefault()
    setSaving(true)
    setErrors({})
    setMessage(null)
    try {
      const r = await adminAPI.createUser({
        firstName: form.firstName.trim(),
        lastName:  form.lastName.trim(),
        email:     form.email.trim(),
        role:      role || undefined,
      })
      onCreated(r.data)
    } catch (err) {
      const data = err.response?.data || {}
      if (err.response?.status === 400 && !data.message) setErrors(data)
      else setMessage(data.message || "Impossible de créer le compte.")
    } finally {
      setSaving(false)
    }
  }

  const acceptedDomains = Object.keys(domains)

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-labelledby="add-user-title"
      style={{
        position: 'fixed', inset: 0, zIndex: 1000,
        display: 'flex', alignItems: 'center', justifyContent: 'center',
        background: 'rgba(4,8,20,0.65)', backdropFilter: 'blur(4px)', padding: 24,
      }}
      onClick={e => { if (e.target === e.currentTarget && !saving) onClose() }}
    >
      <form onSubmit={submit} style={{
        background: 'var(--glass-strong)', backdropFilter: 'var(--blur)', border: '1px solid var(--glass-border)',
        borderRadius: 14, padding: '28px 28px 24px', maxWidth: 480, width: '100%',
        boxShadow: '0 20px 50px rgba(0,0,0,0.25)', maxHeight: '90vh', overflowY: 'auto',
      }}>
        <h2 id="add-user-title" style={{ fontSize: 18, fontWeight: 700, color: '#7DD3FC', marginBottom: 6 }}>
          ➕ Ajouter un utilisateur
        </h2>
        <p style={{ fontSize: 13, color: '#AAB5C8', lineHeight: 1.6, marginBottom: 18 }}>
          L'utilisateur recevra un e-mail avec un lien d'activation (valable 72 h) pour choisir lui-même
          son mot de passe.
        </p>

        {message && <div className="alert alert-error">⚠️ {message}</div>}

        <div style={{ display: 'flex', gap: 12 }}>
          <div className="form-group" style={{ flex: 1 }}>
            <label>Prénom</label>
            <input name="firstName" value={form.firstName} onChange={change} required maxLength={100}
                   className={errors.firstName ? 'error' : ''} autoFocus />
            {errors.firstName && <span className="error-text">{errors.firstName}</span>}
          </div>
          <div className="form-group" style={{ flex: 1 }}>
            <label>Nom</label>
            <input name="lastName" value={form.lastName} onChange={change} required maxLength={100}
                   className={errors.lastName ? 'error' : ''} />
            {errors.lastName && <span className="error-text">{errors.lastName}</span>}
          </div>
        </div>

        <div className="form-group">
          <label>E-mail institutionnel</label>
          <input type="email" name="email" value={form.email} onChange={change} required maxLength={150}
                 placeholder={acceptedDomains.length ? `prenom.nom@${acceptedDomains[0]}` : 'prenom.nom@…'}
                 className={errors.email || !domainKnown ? 'error' : ''} />
          {errors.email && <span className="error-text">{errors.email}</span>}
          {!errors.email && !domainKnown && (
            <span className="error-text">
              Domaine non accepté. Domaines autorisés : {acceptedDomains.join(', ')}
            </span>
          )}
        </div>

        <div className="form-group">
          <label>Rôle</label>
          <select name="role" value={role} onChange={change} required>
            <option value="" disabled>Choisir un rôle</option>
            {Object.entries(ROLE_LABELS).map(([k, v]) => (
              <option key={k} value={k}>{v}{k === suggested ? ' (suggéré par l\'adresse)' : ''}</option>
            ))}
          </select>
          {errors.role && <span className="error-text">{errors.role}</span>}
        </div>

        <div style={{ display: 'flex', gap: 10, justifyContent: 'flex-end', marginTop: 8 }}>
          <button type="button" className="btn btn-outline" style={{ width: 'auto', padding: '10px 20px', fontSize: 14 }}
                  onClick={onClose} disabled={saving}>
            Annuler
          </button>
          <button type="submit" className="btn btn-primary" style={{ width: 'auto', padding: '10px 20px', fontSize: 14 }}
                  disabled={saving || !domainKnown || !role}>
            {saving && <span className="spinner" />}
            {saving ? 'Création…' : 'Créer le compte'}
          </button>
        </div>
      </form>
    </div>
  )
}
