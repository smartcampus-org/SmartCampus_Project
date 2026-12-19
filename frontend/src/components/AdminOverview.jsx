import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { adminAPI } from '../services/api'
import { ROLE_LABELS, Pill, timeAgo } from '../utils/labels'

/**
 * Sprint 5 — RM-STAT-06 — Tableau de bord Admin : comptes, activité du jour, alertes de sécurité.
 */
export default function AdminOverview() {
  const [d, setD] = useState(null)
  const [error, setError] = useState(null)

  useEffect(() => {
    adminAPI.getDashboard().then(r => setD(r.data)).catch(() => setError('Tableau de bord indisponible.'))
  }, [])

  if (error) return <div className="alert alert-error">{error}</div>
  if (!d) return <p style={{ color: 'var(--gray-400)' }}>Chargement…</p>

  const a = d.accounts
  const TILES = [
    { icon: '👥', label: 'Comptes', value: a.total, sub: `${a.active} actifs`, to: '/admin/users' },
    { icon: '🔒', label: 'Verrouillés', value: a.locked, to: '/admin/users?state=VERROUILLE', alert: a.locked > 0 },
    { icon: '⛔', label: 'Désactivés', value: a.disabled, to: '/admin/users?state=DESACTIVE' },
    { icon: '✉️', label: 'Admins à confirmer', value: a.pendingVerification, alert: a.pendingVerification > 0 },
    { icon: '📅', label: "Réservations aujourd'hui", value: d.bookingsToday },
    { icon: '📥', label: 'Demandes en attente', value: d.pendingRequests },
    { icon: '⚠️', label: 'Signalements ouverts', value: d.openReports },
    { icon: '🚫', label: 'Échecs de connexion (24 h)', value: d.failedLogins24h, sub: `${d.lockouts7d} verrouillage(s) sur 7 j`, alert: d.lockouts7d > 0 },
  ]

  return (
    <section style={{ marginBottom: 24 }}>
      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(170px, 1fr))', gap: 12, marginBottom: 16 }}>
        {TILES.map(t => {
          const tile = (
            <div className="profile-card" style={{ padding: '14px 16px', marginBottom: 0, height: '100%',
                  borderLeft: t.alert ? '4px solid #FCA5A5' : '4px solid transparent' }}>
              <div style={{ fontSize: 20 }}>{t.icon}</div>
              <div style={{ fontSize: 26, fontWeight: 800, color: 'var(--gray-800)' }}>{t.value}</div>
              <div style={{ fontSize: 12, fontWeight: 600, color: 'var(--gray-600)' }}>{t.label}</div>
              {t.sub && <div style={{ fontSize: 11, color: 'var(--gray-500)' }}>{t.sub}</div>}
            </div>
          )
          return t.to ? <Link key={t.label} to={t.to} style={{ textDecoration: 'none' }}>{tile}</Link> : <div key={t.label}>{tile}</div>
        })}
      </div>

      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(300px, 1fr))', gap: 16 }}>
        <div className="profile-card" style={{ marginBottom: 0 }}>
          <h2 style={{ marginBottom: 8 }}>👥 Comptes par rôle</h2>
          <table style={{ width: '100%', fontSize: 13, borderCollapse: 'collapse' }}>
            <tbody>
              {a.byRole.map(r => (
                <tr key={r.role} style={{ borderTop: '1px solid rgba(255,255,255,.14)' }}>
                  <td style={{ padding: '6px 0' }}>{ROLE_LABELS[r.role] || r.role}</td>
                  <td style={{ textAlign: 'right' }}>{r.total} <span style={{ color: 'var(--gray-500)' }}>({r.active} actifs)</span></td>
                </tr>
              ))}
            </tbody>
          </table>
          <p style={{ fontSize: 11, color: 'var(--gray-400)', marginTop: 8 }}>
            Jetons révoqués stockés : {d.tokenBlacklistStore === 'redis' ? 'Redis (partagé)' : 'en mémoire'}
          </p>
        </div>

        <div className="profile-card" style={{ marginBottom: 0 }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 8 }}>
            <h2 style={{ margin: 0 }}>🛡️ Alertes de sécurité (7 jours)</h2>
            <Link to="/admin/journal" style={{ fontSize: 12 }}>Journal →</Link>
          </div>
          {d.securityAlerts.length === 0
            ? <p style={{ fontSize: 13, color: 'var(--gray-400)' }}>Aucune alerte récente.</p>
            : (
              <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
                {d.securityAlerts.map(l => (
                  <div key={l.id} style={{ fontSize: 13, borderBottom: '1px solid var(--gray-100)', paddingBottom: 6 }}>
                    <div style={{ display: 'flex', justifyContent: 'space-between', gap: 8 }}>
                      <strong>{l.eventType}</strong>
                      {l.outcome === 'FAILURE'
                        ? <Pill bg="rgba(248,113,113,.16)" color="#FCA5A5">✕ Échec</Pill>
                        : <Pill bg="rgba(56,189,248,.16)" color="#7DD3FC">✓ Succès</Pill>}
                    </div>
                    <div style={{ color: 'var(--gray-600)' }}>{l.details}</div>
                    <div style={{ fontSize: 11, color: 'var(--gray-400)' }}>{l.email} · {timeAgo(l.createdAt)}</div>
                  </div>
                ))}
              </div>
            )}
        </div>
      </div>
    </section>
  )
}
