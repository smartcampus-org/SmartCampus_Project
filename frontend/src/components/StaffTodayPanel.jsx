import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { personnelAPI } from '../services/api'
import { REPORT_CATEGORIES, REPORT_STATUS, Pill, timeAgo } from '../utils/labels'

/**
 * Sprint 5 — RM-PERS-01 — Vue du jour du Personnel : demandes à traiter, salles occupées
 * maintenant, planning du jour, salles en maintenance, signalements ouverts. Rafraîchie chaque minute.
 */
const time = (iso) => new Date(iso).toLocaleTimeString('fr-FR', { hour: '2-digit', minute: '2-digit' })
const dayTime = (iso) => new Date(iso).toLocaleString('fr-FR', { weekday: 'short', day: '2-digit', month: 'short', hour: '2-digit', minute: '2-digit' })

export default function StaffTodayPanel() {
  const [data,  setData]  = useState(null)
  const [error, setError] = useState(null)

  useEffect(() => {
    let alive = true
    const load = () => personnelAPI.getDashboard()
      .then(r => { if (alive) { setData(r.data); setError(null) } })
      .catch(() => { if (alive) setError('Vue du jour indisponible.') })
    load()
    const t = setInterval(load, 60_000)
    return () => { alive = false; clearInterval(t) }
  }, [])

  if (error) return <div className="alert alert-error">{error}</div>
  if (!data) return <div style={{ padding: 24, color: 'var(--gray-400)' }}>Chargement de la vue du jour…</div>

  const KPIS = [
    { icon: '📥', label: 'Demandes en attente', value: data.pendingCount, to: '/demandes-reservations', bg: 'rgba(251,191,36,.16)', color: '#FCD34D' },
    { icon: '🟢', label: 'Salles occupées maintenant', value: data.occupiedNow.length, bg: 'rgba(56,189,248,.16)', color: '#7DD3FC' },
    { icon: '🔧', label: 'Salles en maintenance', value: data.inMaintenance.length, bg: 'rgba(56,189,248,.16)', color: '#7DD3FC' },
    { icon: '⚠️', label: 'Signalements ouverts', value: data.openReports, sub: `${data.inProgressReports} en cours`, to: '/signalements', bg: 'rgba(248,113,113,.16)', color: '#FCA5A5' },
    { icon: '⛔', label: 'Équipements en panne', value: data.equipmentOutOfOrder, to: '/equipements', bg: 'rgba(255,255,255,.06)', color: '#7DD3FC' },
  ]

  return (
    <section style={{ marginBottom: 24 }}>
      <h2 style={{ fontSize: 18, fontWeight: 800, margin: '0 0 12px' }}>
        📅 Aujourd'hui, {new Date(data.date).toLocaleDateString('fr-FR', { weekday: 'long', day: 'numeric', month: 'long' })}
      </h2>

      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(160px, 1fr))', gap: 12, marginBottom: 16 }}>
        {KPIS.map(k => {
          const tile = (
            <div style={{ background: k.bg, color: k.color, borderRadius: 'var(--radius)', padding: '14px 16px', boxShadow: 'var(--shadow)', height: '100%' }}>
              <div style={{ fontSize: 22 }}>{k.icon}</div>
              <div style={{ fontSize: 26, fontWeight: 800 }}>{k.value}</div>
              <div style={{ fontSize: 12, fontWeight: 600 }}>{k.label}</div>
              {k.sub && <div style={{ fontSize: 11, opacity: 0.8 }}>{k.sub}</div>}
            </div>
          )
          return k.to ? <Link key={k.label} to={k.to} style={{ textDecoration: 'none' }}>{tile}</Link> : <div key={k.label}>{tile}</div>
        })}
      </div>

      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(300px, 1fr))', gap: 16 }}>
        <Panel title="📥 Demandes à traiter" link={data.pendingCount > 0 ? { to: '/demandes-reservations', label: 'Tout traiter' } : null}
               empty="Aucune demande en attente.">
          {data.pendingSoonest.map(b => (
            <Row key={b.id} left={<><strong>{b.roomNumber}</strong> · {b.userName}</>}
                 right={<span title="Début du créneau">{dayTime(b.startTime)}</span>}
                 sub={b.expiresAt ? `expire ${dayTime(b.expiresAt)}` : null} />
          ))}
        </Panel>

        <Panel title="🟢 Occupées maintenant" empty="Aucune salle occupée en ce moment.">
          {data.occupiedNow.map(o => (
            <Row key={o.bookingId} left={<><Link to={`/rooms/${o.roomId}`}><strong>{o.roomNumber}</strong></Link> · {o.bookedBy}</>}
                 right={`jusqu'à ${time(o.until)}`} sub={o.buildingName} />
          ))}
        </Panel>

        <Panel title="🗓️ Planning du jour" empty="Aucune réservation aujourd'hui.">
          {data.todaySchedule.map(b => (
            <Row key={b.id} left={<><strong>{b.roomNumber}</strong> · {b.userName}</>}
                 right={`${time(b.startTime)} – ${time(b.endTime)}`}
                 sub={b.status === 'EN_ATTENTE' ? '⏳ en attente' : null} />
          ))}
        </Panel>

        <Panel title="🔧 En maintenance" empty="Aucune salle en maintenance.">
          {data.inMaintenance.map(r => (
            <Row key={r.roomId} left={<><Link to={`/rooms/${r.roomId}`}><strong>{r.roomNumber}</strong></Link> · {r.roomName}</>}
                 right={r.openReports > 0 ? <Pill bg="rgba(248,113,113,.16)" color="#FCA5A5">{r.openReports} signalement(s)</Pill> : null}
                 sub={r.since ? `depuis ${timeAgo(r.since)}` : null} />
          ))}
        </Panel>

        <Panel title="⚠️ Signalements les plus anciens" link={{ to: '/signalements', label: 'Voir tout' }}
               empty="Aucun signalement ouvert.">
          {data.oldestReports.map(r => (
            <Row key={r.id} left={<><strong>{r.roomNumber}</strong> · {REPORT_CATEGORIES[r.category] || r.category}{r.equipmentName ? ` · ${r.equipmentName}` : ''}</>}
                 right={<Pill bg={REPORT_STATUS[r.status].bg} color={REPORT_STATUS[r.status].color}>{REPORT_STATUS[r.status].label}</Pill>}
                 sub={timeAgo(r.createdAt)} />
          ))}
        </Panel>
      </div>
    </section>
  )
}

function Panel({ title, link, empty, children }) {
  const items = Array.isArray(children) ? children : [children]
  return (
    <div className="profile-card" style={{ padding: '14px 18px', marginBottom: 0 }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 8 }}>
        <h3 style={{ fontSize: 15, fontWeight: 700, margin: 0 }}>{title}</h3>
        {link && <Link to={link.to} style={{ fontSize: 12 }}>{link.label} →</Link>}
      </div>
      {items.length === 0
        ? <p style={{ fontSize: 13, color: 'var(--gray-400)', margin: 0 }}>{empty}</p>
        : <div style={{ display: 'flex', flexDirection: 'column', gap: 8, maxHeight: 260, overflowY: 'auto' }}>{items}</div>}
    </div>
  )
}

function Row({ left, right, sub }) {
  return (
    <div style={{ display: 'flex', justifyContent: 'space-between', gap: 8, fontSize: 13, borderBottom: '1px solid var(--gray-100)', paddingBottom: 6 }}>
      <div>
        <div>{left}</div>
        {sub && <div style={{ fontSize: 11, color: 'var(--gray-500)' }}>{sub}</div>}
      </div>
      <div style={{ whiteSpace: 'nowrap', color: 'var(--gray-600)' }}>{right}</div>
    </div>
  )
}
