import { useCallback, useEffect, useState } from 'react'
import Navbar from '../components/Navbar'
import BarChart from '../components/BarChart'
import { adminAPI } from '../services/api'
import { ROLE_LABELS } from '../utils/labels'

/**
 * Sprint 5 — RM-STAT-01 à 05 — Statistiques de l'Administrateur sur une période.
 */
const iso = (d) => d.toISOString().slice(0, 10)
const daysAgo = (n) => { const d = new Date(); d.setDate(d.getDate() - n); return d }
const PRESETS = [
  { label: '7 jours', days: 7 },
  { label: '30 jours', days: 30 },
  { label: '90 jours', days: 90 },
  { label: '1 an', days: 365 },
]

export default function AdminStats() {
  const [from, setFrom] = useState(iso(daysAgo(29)))
  const [to, setTo]     = useState(iso(new Date()))
  const [data, setData] = useState(null)
  const [error, setError] = useState(null)
  const [loading, setLoading] = useState(true)

  const load = useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      const r = await adminAPI.getStats({ from, to })
      setData(r.data)
    } catch (err) {
      setError(err.response?.data?.message || 'Statistiques indisponibles.')
    } finally {
      setLoading(false)
    }
  }, [from, to])

  useEffect(() => { load() }, [load])

  const preset = (days) => { setFrom(iso(daysAgo(days - 1))); setTo(iso(new Date())) }

  return (
    <div style={{ minHeight: '100vh', background: 'rgba(56,189,248,.16)' }}>
      <Navbar />
      <main className="dashboard" style={{ maxWidth: 1100 }}>
        <h1 style={{ fontSize: 24, fontWeight: 800 }}>📊 Statistiques</h1>
        <p style={{ color: 'var(--gray-500)', fontSize: 14, marginTop: 4 }}>
          Réservations confirmées, comptées entre 8 h et 20 h, tous les jours de la période.
        </p>

        {/* Filtres : une seule ligne au-dessus des graphiques */}
        <div className="profile-card" style={{ display: 'flex', gap: 10, alignItems: 'center', flexWrap: 'wrap', padding: '12px 16px', margin: '16px 0' }}>
          {PRESETS.map(p => (
            <button key={p.days} className="btn btn-outline" style={{ width: 'auto', padding: '6px 12px', fontSize: 13 }}
                    onClick={() => preset(p.days)}>{p.label}</button>
          ))}
          <span style={{ flex: 1 }} />
          <label style={{ fontSize: 13 }}>Du <input type="date" value={from} max={to} onChange={e => setFrom(e.target.value)} /></label>
          <label style={{ fontSize: 13 }}>au <input type="date" value={to} min={from} onChange={e => setTo(e.target.value)} /></label>
        </div>

        {error && <div className="alert alert-error">{error}</div>}
        {loading && !data && <p style={{ color: 'var(--gray-400)' }}>Chargement…</p>}

        {data && (
          <div style={{ opacity: loading ? 0.6 : 1 }}>
            {/* Chiffres clés */}
            <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(180px, 1fr))', gap: 12, marginBottom: 16 }}>
              <Tile label="Taux d'occupation global" value={`${data.occupancy.rate.toLocaleString('fr-FR')} %`}
                    sub={`${data.occupancy.bookedHours.toLocaleString('fr-FR')} h sur ${data.occupancy.availableHours.toLocaleString('fr-FR')} h · ${data.occupancy.rooms} salles`} />
              <Tile label="Demandes étudiantes" value={data.requestOutcomes.total} sub={`créées du ${fmtDate(data.period.from)} au ${fmtDate(data.period.to)}`} />
              <Tile label="Confirmées" value={`${data.requestOutcomes.confirmedRate.toLocaleString('fr-FR')} %`} sub={`${data.requestOutcomes.byStatus.CONFIRMEE ?? 0} demande(s)`} />
              <Tile label="Refusées" value={`${data.requestOutcomes.rejectedRate.toLocaleString('fr-FR')} %`} sub={`${data.requestOutcomes.byStatus.REFUSEE ?? 0} demande(s)`} />
              <Tile label="Expirées" value={`${data.requestOutcomes.expiredRate.toLocaleString('fr-FR')} %`} sub={`${data.requestOutcomes.byStatus.EXPIREE ?? 0} demande(s)`} />
            </div>
            <p style={{ fontSize: 12, color: 'var(--gray-500)', marginTop: -6, marginBottom: 16 }}>
              Les parts portent sur les demandes décidées (confirmées, refusées ou expirées). En attente : {data.requestOutcomes.byStatus.EN_ATTENTE ?? 0},
              annulées : {data.requestOutcomes.byStatus.ANNULEE ?? 0}.
            </p>

            <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(420px, 1fr))', gap: 16 }}>
              <Card>
                <BarChart title="⏰ Heures de pointe (heures réservées)" unit=" h"
                          data={data.peakHours.map(h => ({ label: `${h.hour}h`, value: h.bookedHours }))} />
              </Card>
              <Card>
                <BarChart title="📆 Par jour de la semaine (heures réservées)" unit=" h"
                          data={data.byWeekday.map(d => ({ label: d.label.slice(0, 3), value: d.bookedHours }))} />
              </Card>
              <Card>
                <BarChart title="🏢 Occupation par bâtiment (heures réservées)" unit=" h" horizontal
                          data={data.byBuilding.map(b => ({ label: b.buildingName, value: b.bookedHours,
                                  text: `${b.bookedHours} h · ${b.rate.toLocaleString('fr-FR')} %`, hint: `${b.rooms} salle(s)` }))} />
              </Card>
              <Card>
                <h3 style={{ fontSize: 15, fontWeight: 700, margin: '0 0 8px' }}>👥 Utilisateurs par rôle</h3>
                <table style={{ width: '100%', fontSize: 13, borderCollapse: 'collapse' }}>
                  <thead><tr style={{ color: 'var(--gray-500)', textAlign: 'left' }}><th>Rôle</th><th style={{ textAlign: 'right' }}>Comptes</th><th style={{ textAlign: 'right' }}>Actifs</th></tr></thead>
                  <tbody>
                    {data.usersByRole.map(r => (
                      <tr key={r.role} style={{ borderTop: '1px solid rgba(255,255,255,.14)' }}>
                        <td style={{ padding: '6px 0' }}>{ROLE_LABELS[r.role] || r.role}</td>
                        <td style={{ textAlign: 'right' }}>{r.total}</td>
                        <td style={{ textAlign: 'right' }}>{r.active}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </Card>
              <Card>
                <RoomList title="🔝 Salles les plus utilisées" rooms={data.mostUsedRooms} />
              </Card>
              <Card>
                <RoomList title="🔻 Salles les moins utilisées" rooms={data.leastUsedRooms} />
              </Card>
            </div>

            <Card style={{ marginTop: 16 }}>
              <BarChart title="🚪 Occupation par salle (heures réservées et taux)" unit=" h" horizontal
                        data={data.byRoom.map(r => ({ label: r.roomNumber, value: r.bookedHours,
                                text: `${r.bookedHours} h · ${r.rate.toLocaleString('fr-FR')} %`, hint: `${r.bookings} réservation(s)` }))} />
            </Card>
          </div>
        )}
      </main>
    </div>
  )
}

function fmtDate(s) {
  return new Date(s).toLocaleDateString('fr-FR', { day: 'numeric', month: 'short' })
}

function Tile({ label, value, sub }) {
  return (
    <div className="profile-card" style={{ padding: '14px 16px', marginBottom: 0 }}>
      <div style={{ fontSize: 12, color: 'var(--gray-500)', fontWeight: 600 }}>{label}</div>
      <div style={{ fontSize: 26, fontWeight: 800, color: 'var(--gray-800)' }}>{value}</div>
      {sub && <div style={{ fontSize: 11, color: 'var(--gray-500)' }}>{sub}</div>}
    </div>
  )
}

function Card({ children, style }) {
  return <div className="profile-card" style={{ padding: '16px 18px', marginBottom: 0, ...style }}>{children}</div>
}

function RoomList({ title, rooms }) {
  return (
    <>
      <h3 style={{ fontSize: 15, fontWeight: 700, margin: '0 0 8px' }}>{title}</h3>
      {rooms.length === 0 ? <p style={{ fontSize: 13, color: 'var(--gray-400)' }}>Aucune salle.</p> : (
        <ol style={{ margin: 0, paddingLeft: 18, fontSize: 13 }}>
          {rooms.map(r => (
            <li key={r.roomId} style={{ padding: '3px 0' }}>
              <strong>{r.roomNumber}</strong> {r.roomName ? `— ${r.roomName}` : ''}
              <span style={{ float: 'right', color: 'var(--gray-600)' }}>{r.rate.toLocaleString('fr-FR')} % · {r.bookedHours} h</span>
            </li>
          ))}
        </ol>
      )}
    </>
  )
}
