import { useState, useEffect, useCallback } from 'react'
import { useParams, Link } from 'react-router-dom'
import Navbar from '../components/Navbar'
import ConfirmModal from '../components/ConfirmModal'
import { adminAPI } from '../services/api'
import { ROLE_LABELS, Pill, formatDateTime } from '../utils/labels'
import { AccountStateBadge } from './AdminUsers'

/**
 * Sprint 4 — ADMIN — Fiche utilisateur : désactivation / réactivation, déverrouillage,
 * lien de réinitialisation et changement de rôle (RM-AUTH-12/13, RM-ADM-02 à 06).
 */
export default function AdminUserDetail() {
  const { id } = useParams()
  const me = (() => { try { return JSON.parse(localStorage.getItem('user')) } catch { return null } })()

  const [data,    setData]    = useState(null)
  const [loading, setLoading] = useState(true)
  const [error,   setError]   = useState(null)
  const [notice,  setNotice]  = useState(null)
  const [newRole, setNewRole] = useState('')
  const [reason,  setReason]  = useState('')
  const [pending, setPending] = useState(null) // { title, message, danger, run }
  const [busy,    setBusy]    = useState(false)

  const load = useCallback(async () => {
    try {
      const r = await adminAPI.getUser(id)
      setData(r.data)
      setNewRole(r.data.user.role)
    } catch (err) {
      setError(err.response?.status === 404 ? 'Utilisateur introuvable.' : 'Impossible de charger la fiche.')
    } finally {
      setLoading(false)
    }
  }, [id])

  useEffect(() => { load() }, [load])

  const act = async (fn, success) => {
    setBusy(true)
    try {
      await fn()
      setNotice({ type: 'success', message: success })
      setReason('')
      await load()
    } catch (err) {
      setNotice({ type: 'error', message: err.response?.data?.message || err.response?.data?.role || 'Action impossible.' })
    } finally {
      setBusy(false)
      setPending(null)
    }
  }

  if (loading) return <Shell><div style={{ padding: 40, textAlign: 'center', color: 'var(--gray-400)' }}>Chargement…</div></Shell>
  if (error)   return <Shell><div className="alert alert-error">{error}</div></Shell>

  const u = data.user
  const isMe = me?.email?.toLowerCase() === u.email.toLowerCase()
  const small = { width: 'auto', padding: '8px 16px', fontSize: 14 }

  return (
    <Shell>
      <div style={{ marginBottom: 16 }}>
        <Link to="/admin/users" style={{ color: 'var(--primary)', fontSize: 14, textDecoration: 'none' }}>← Retour aux utilisateurs</Link>
      </div>

      {notice && <div className={`alert ${notice.type === 'success' ? 'alert-success' : 'alert-error'}`}>{notice.message}</div>}

      <div className="profile-card" style={{ marginBottom: 16 }}>
        <div style={{ display: 'flex', justifyContent: 'space-between', flexWrap: 'wrap', gap: 12 }}>
          <div>
            <h1 style={{ fontSize: 22, fontWeight: 800 }}>{u.firstName} {u.lastName} {isMe && <span style={{ fontSize: 13, color: 'var(--gray-400)' }}>(vous)</span>}</h1>
            <div style={{ color: 'var(--gray-500)', marginTop: 2 }}>{u.email}</div>
          </div>
          <div style={{ display: 'flex', gap: 6, alignItems: 'flex-start' }}>
            <Pill bg="rgba(56,189,248,.16)" color="#7DD3FC">{ROLE_LABELS[u.role] || u.role}</Pill>
            <AccountStateBadge user={u} />
          </div>
        </div>

        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(180px, 1fr))', gap: 12, marginTop: 16, fontSize: 14 }}>
          <Info label="Créé le" value={formatDateTime(u.createdAt)} />
          <Info label="Dernière connexion" value={formatDateTime(u.lastLoginAt)} />
          <Info label="Échecs de connexion" value={u.failedLoginAttempts} />
          <Info label="Verrouillé jusqu'à" value={u.locked ? formatDateTime(u.lockedUntil) : '—'} />
          <Info label="Réservations" value={data.bookingsCount} />
        </div>
      </div>

      {/* Actions sur le compte */}
      <div className="profile-card" style={{ marginBottom: 16 }}>
        <h3 style={{ fontSize: 16, fontWeight: 700, marginBottom: 12 }}>Compte</h3>
        <div className="form-group" style={{ maxWidth: 480 }}>
          <label>Motif (facultatif, enregistré dans le journal)</label>
          <input value={reason} maxLength={200} onChange={e => setReason(e.target.value)} placeholder="ex : fin de scolarité" />
        </div>
        <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
          {u.enabled ? (
            <button className="btn btn-danger" style={small} disabled={busy || isMe}
                    title={isMe ? 'Vous ne pouvez pas désactiver votre propre compte' : ''}
                    onClick={() => setPending({
                      title: 'Désactiver ce compte ?',
                      message: "L'utilisateur sera déconnecté immédiatement, ne pourra plus se connecter, et ses réservations à venir seront annulées.",
                      danger: true,
                      run: () => act(() => adminAPI.disableUser(u.id, reason), 'Compte désactivé.'),
                    })}>
              ⛔ Désactiver
            </button>
          ) : (
            <button className="btn btn-primary" style={small} disabled={busy}
                    onClick={() => act(() => adminAPI.enableUser(u.id, reason), 'Compte réactivé.')}>
              ✓ Réactiver
            </button>
          )}
          {u.locked && (
            <button className="btn btn-outline" style={small} disabled={busy}
                    onClick={() => act(() => adminAPI.unlockUser(u.id), 'Compte déverrouillé.')}>
              🔓 Déverrouiller
            </button>
          )}
          <button className="btn btn-outline" style={small} disabled={busy || !u.enabled}
                  onClick={() => act(() => adminAPI.sendResetLink(u.id), 'Lien de réinitialisation envoyé (valable 30 minutes).')}>
            ✉️ Envoyer un lien de réinitialisation
          </button>
        </div>
      </div>

      {/* Rôle */}
      <div className="profile-card" style={{ marginBottom: 16 }}>
        <h3 style={{ fontSize: 16, fontWeight: 700, marginBottom: 4 }}>Rôle</h3>
        {isMe ? (
          <p style={{ fontSize: 14, color: 'var(--gray-500)' }}>Vous ne pouvez pas modifier votre propre rôle (RM-AUTH-12).</p>
        ) : (
          <>
            <p style={{ fontSize: 13, color: 'var(--gray-500)', marginBottom: 12 }}>
              Le changement est journalisé et l'utilisateur est déconnecté de toutes ses sessions.
            </p>
            <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap', alignItems: 'center' }}>
              <select value={newRole} onChange={e => setNewRole(e.target.value)}
                      style={{ padding: '8px 12px', borderRadius: 8, border: '1px solid var(--gray-300)' }}>
                {Object.entries(ROLE_LABELS).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
              </select>
              <button className="btn btn-primary" style={small} disabled={busy || newRole === u.role}
                      onClick={() => setPending({
                        title: `Passer ${u.firstName} en ${ROLE_LABELS[newRole]} ?`,
                        message: newRole === 'ADMIN'
                          ? "L'utilisateur sera déconnecté. Un Admin ne réserve pas : ses réservations à venir seront annulées."
                          : "L'utilisateur sera déconnecté et devra se reconnecter.",
                        danger: false,
                        run: () => act(() => adminAPI.changeRole(u.id, newRole, reason), `Rôle modifié : ${ROLE_LABELS[newRole]}.`),
                      })}>
                Changer le rôle
              </button>
            </div>
          </>
        )}
      </div>

      {/* Dernières actions */}
      <div className="profile-card">
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 12 }}>
          <h3 style={{ fontSize: 16, fontWeight: 700 }}>Dernières actions</h3>
          <Link to={`/admin/journal?email=${encodeURIComponent(u.email)}`} style={{ fontSize: 13, color: 'var(--primary)' }}>
            Voir dans le journal →
          </Link>
        </div>
        {data.recentActivity.length === 0 && <p style={{ fontSize: 14, color: 'var(--gray-500)' }}>Aucune action enregistrée.</p>}
        {data.recentActivity.map(a => (
          <div key={a.id} style={{ display: 'flex', gap: 12, padding: '8px 0', borderTop: '1px solid var(--gray-100)', fontSize: 13 }}>
            <span style={{ color: 'var(--gray-400)', whiteSpace: 'nowrap' }}>{formatDateTime(a.createdAt)}</span>
            <span style={{ fontWeight: 600, color: a.outcome === 'FAILURE' ? '#FCA5A5' : 'var(--gray-700)' }}>{a.eventType}</span>
            <span style={{ color: 'var(--gray-600)' }}>{a.details}</span>
          </div>
        ))}
      </div>

      <ConfirmModal
        isOpen={!!pending}
        title={pending?.title}
        message={pending?.message}
        danger={pending?.danger}
        loading={busy}
        onConfirm={() => pending?.run()}
        onCancel={() => setPending(null)}
      />
    </Shell>
  )
}

function Shell({ children }) {
  return (
    <div style={{ minHeight: '100vh', background: 'rgba(56,189,248,.16)' }}>
      <Navbar />
      <main className="dashboard" style={{ maxWidth: 900 }}>{children}</main>
    </div>
  )
}

function Info({ label, value }) {
  return (
    <div>
      <div style={{ fontSize: 12, color: 'var(--gray-400)' }}>{label}</div>
      <div style={{ fontWeight: 600 }}>{value ?? '—'}</div>
    </div>
  )
}
