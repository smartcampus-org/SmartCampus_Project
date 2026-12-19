import { useEffect, useMemo, useState } from 'react'
import Navbar from '../components/Navbar'
import { adminAPI } from '../services/api'
import { ROLE_LABELS, formatDateTime } from '../utils/labels'

/**
 * Sprint 5 — RM-PARAM — Paramètres réglables par l'Administrateur :
 * délais de réservation, quotas, domaines email acceptés. Chaque changement est journalisé.
 */
const parseDomains = (v) => (v || '').split(',').filter(Boolean).map(p => {
  const [domain, role] = p.split('=')
  return { domain: domain.trim(), role: (role || 'ETUDIANT').trim() }
})
const formatDomains = (rows) => rows.filter(r => r.domain.trim()).map(r => `${r.domain.trim()}=${r.role}`).join(',')

export default function AdminSettings() {
  const [settings, setSettings] = useState([])
  const [draft, setDraft]       = useState({})
  const [reason, setReason]     = useState('')
  const [notice, setNotice]     = useState(null)
  const [busy, setBusy]         = useState(false)

  const apply = (list) => {
    setSettings(list)
    setDraft(Object.fromEntries(list.map(s => [s.key, s.value])))
  }

  useEffect(() => {
    adminAPI.getSettings().then(r => apply(r.data))
      .catch(() => setNotice({ type: 'error', message: 'Paramètres indisponibles.' }))
  }, [])

  const groups = useMemo(() => {
    const g = {}
    settings.forEach(s => { (g[s.group] = g[s.group] || []).push(s) })
    return g
  }, [settings])

  const changed = settings.filter(s => String(draft[s.key] ?? '') !== String(s.value))

  const save = async (values) => {
    setBusy(true)
    setNotice(null)
    try {
      const r = await adminAPI.updateSettings(values, reason || undefined)
      apply(r.data)
      setReason('')
      setNotice({ type: 'success', message: 'Paramètres enregistrés. Ils s\'appliquent tout de suite aux nouvelles demandes.' })
    } catch (err) {
      setNotice({ type: 'error', message: err.response?.data?.message || 'Enregistrement impossible.' })
    } finally {
      setBusy(false)
    }
  }

  return (
    <div style={{ minHeight: '100vh', background: 'rgba(56,189,248,.16)' }}>
      <Navbar />
      <main className="dashboard" style={{ maxWidth: 900 }}>
        <h1 style={{ fontSize: 24, fontWeight: 800 }}>⚙️ Paramètres</h1>
        <p style={{ color: 'var(--gray-500)', fontSize: 14, marginTop: 4, marginBottom: 16 }}>
          Les modifications sont journalisées (avant / après) et s'appliquent immédiatement.
        </p>

        {notice && <div className={`alert ${notice.type === 'success' ? 'alert-success' : 'alert-error'}`}>{notice.message}</div>}

        {Object.entries(groups).map(([group, items]) => (
          <section key={group} className="profile-card" style={{ marginBottom: 16 }}>
            <h2 style={{ marginBottom: 12 }}>{group}</h2>
            {items.map(s => (
              <div key={s.key} style={{ padding: '12px 0', borderTop: '1px solid var(--gray-100)' }}>
                <div style={{ display: 'flex', justifyContent: 'space-between', gap: 12, flexWrap: 'wrap', alignItems: 'flex-start' }}>
                  <div style={{ flex: '1 1 320px' }}>
                    <label htmlFor={s.key} style={{ fontWeight: 600, fontSize: 14 }}>{s.label}</label>
                    <div style={{ fontSize: 12, color: 'var(--gray-500)', marginTop: 2 }}>{s.description}</div>
                    <div style={{ fontSize: 11, color: 'var(--gray-400)', marginTop: 4 }}>
                      Par défaut : {s.type === 'DOMAINS' ? s.defaultValue.split(',').join(', ') : s.defaultValue}
                      {s.modified && s.updatedBy && ` · modifié par ${s.updatedBy} le ${formatDateTime(s.updatedAt)}`}
                    </div>
                  </div>
                  {s.type === 'INTEGER' && (
                    <input id={s.key} type="number" min={s.min} max={s.max} value={draft[s.key] ?? ''}
                           onChange={e => setDraft(d => ({ ...d, [s.key]: e.target.value }))}
                           style={{ width: 110, padding: '8px 10px', borderRadius: 8, border: '1px solid var(--gray-300)' }} />
                  )}
                </div>
                {s.type === 'DOMAINS' && (
                  <DomainsEditor value={draft[s.key] ?? ''} onChange={v => setDraft(d => ({ ...d, [s.key]: v }))} />
                )}
                {s.modified && (
                  <button type="button" disabled={busy} onClick={() => save({ [s.key]: '' })}
                          style={{ background: 'none', border: 'none', color: 'var(--primary)', cursor: 'pointer', fontSize: 12, padding: 0, marginTop: 6 }}>
                    Remettre la valeur par défaut
                  </button>
                )}
              </div>
            ))}
          </section>
        ))}

        {settings.length > 0 && (
          <div className="profile-card" style={{ display: 'flex', gap: 10, alignItems: 'center', flexWrap: 'wrap', position: 'sticky', bottom: 12, zIndex: 5, background: 'var(--glass-strong)' }}>
            <input value={reason} maxLength={200} onChange={e => setReason(e.target.value)}
                   placeholder="Motif (facultatif, noté dans le journal)"
                   style={{ flex: '1 1 260px', padding: '8px 10px', borderRadius: 8, border: '1px solid var(--gray-300)' }} />
            <button className="btn btn-outline" style={{ width: 'auto', padding: '9px 16px' }} disabled={!changed.length || busy}
                    onClick={() => apply(settings)}>Annuler</button>
            <button className="btn btn-primary" style={{ width: 'auto', padding: '9px 16px' }} disabled={!changed.length || busy}
                    onClick={() => save(Object.fromEntries(changed.map(s => [s.key, String(draft[s.key])])))}>
              {busy ? 'Enregistrement…' : `Enregistrer${changed.length ? ` (${changed.length})` : ''}`}
            </button>
          </div>
        )}
      </main>
    </div>
  )
}

function DomainsEditor({ value, onChange }) {
  const rows = parseDomains(value)
  const update = (next) => onChange(formatDomains(next))
  return (
    <div style={{ marginTop: 10 }}>
      {rows.map((r, i) => (
        <div key={i} style={{ display: 'flex', gap: 8, marginBottom: 6, alignItems: 'center' }}>
          <span style={{ color: 'var(--gray-400)' }}>@</span>
          <input value={r.domain} aria-label="Domaine" placeholder="etu.univ.fr"
                 onChange={e => update(rows.map((x, j) => j === i ? { ...x, domain: e.target.value } : x))}
                 style={{ flex: 1, padding: '7px 10px', borderRadius: 8, border: '1px solid var(--gray-300)' }} />
          <select value={r.role} aria-label="Rôle donné"
                  onChange={e => update(rows.map((x, j) => j === i ? { ...x, role: e.target.value } : x))}
                  style={{ padding: '7px 10px', borderRadius: 8, border: '1px solid var(--gray-300)' }}>
            {Object.entries(ROLE_LABELS).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
          </select>
          <button type="button" className="btn btn-outline" style={{ width: 'auto', padding: '6px 10px' }}
                  disabled={rows.length <= 1} onClick={() => update(rows.filter((_, j) => j !== i))}
                  title="Retirer ce domaine">✕</button>
        </div>
      ))}
      <button type="button" className="btn btn-outline" style={{ width: 'auto', padding: '6px 12px', fontSize: 13 }}
              onClick={() => onChange(value + (value ? ',' : '') + 'nouveau.domaine=ETUDIANT')}>
        + Ajouter un domaine
      </button>
      <p style={{ fontSize: 11, color: 'var(--gray-500)', marginTop: 6 }}>
        ⚠️ Un domaine « Admin » crée des comptes Administrateur : ils doivent confirmer leur adresse par email avant de se connecter.
      </p>
    </div>
  )
}
