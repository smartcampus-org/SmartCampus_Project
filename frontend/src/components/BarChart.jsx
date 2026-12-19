import { useState } from 'react'

/**
 * Sprint 5 — Petit graphique en barres, une seule série (pas de bibliothèque).
 * Une teinte (bleu), barres fines arrondies côté valeur, grille discrète, info-bulle au survol,
 * et une vue tableau pour l'accessibilité.
 * Props : data [{ label, value, text?, hint? }], unit, horizontal, height
 * Les barres sont proportionnelles à la plus grande valeur ; l'échelle est rappelée en haut.
 */
const SERIES='#38BDF8'
const GRID='rgba(255,255,255,.10)'

export default function BarChart({ data, unit = '', horizontal = false, height = 180, title }) {
  const [hover, setHover] = useState(null)
  const [asTable, setAsTable] = useState(false)
  const max = Math.max(1, ...data.map(d => d.value))
  const fmt = (v) => `${Number(v).toLocaleString('fr-FR')}${unit}`

  return (
    <div>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 8 }}>
        {title && <h3 style={{ fontSize: 15, fontWeight: 700, margin: 0 }}>{title}</h3>}
        <button type="button" onClick={() => setAsTable(t => !t)}
                style={{ background: 'none', border: 'none', color: 'var(--primary)', cursor: 'pointer', fontSize: 12 }}>
          {asTable ? 'Voir le graphique' : 'Voir en tableau'}
        </button>
      </div>

      {asTable ? (
        <table style={{ width: '100%', fontSize: 13, borderCollapse: 'collapse' }}>
          <tbody>
            {data.map(d => (
              <tr key={d.label} style={{ borderBottom: `1px solid ${GRID}` }}>
                <td style={{ padding: '4px 0' }}>{d.label}</td>
                <td style={{ padding: '4px 0', textAlign: 'right', fontVariantNumeric: 'tabular-nums' }}>{d.text ?? fmt(d.value)}</td>
                {d.hint && <td style={{ padding: '4px 0 4px 12px', color: 'var(--gray-500)' }}>{d.hint}</td>}
              </tr>
            ))}
          </tbody>
        </table>
      ) : horizontal ? (
        <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
          {data.map(d => (
            <div key={d.label} onMouseEnter={() => setHover(d.label)} onMouseLeave={() => setHover(null)}
                 style={{ display: 'grid', gridTemplateColumns: '110px 1fr 110px', alignItems: 'center', gap: 8, fontSize: 12, padding: '2px 0' }}>
              <span style={{ overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }} title={d.label}>{d.label}</span>
              <div style={{ background: 'rgba(255,255,255,.06)', height: 10, borderRadius: 4 }}>
                <div style={{ width: `${(d.value / max) * 100}%`, height: '100%', background: SERIES,
                              borderRadius: '0 4px 4px 0', opacity: hover && hover !== d.label ? 0.45 : 1 }} />
              </div>
              <span style={{ textAlign: 'right', whiteSpace: 'nowrap', fontVariantNumeric: 'tabular-nums', color: 'var(--gray-700)' }}>
                {hover === d.label && d.hint ? d.hint : (d.text ?? fmt(d.value))}
              </span>
            </div>
          ))}
        </div>
      ) : (
        <div style={{ position: 'relative' }}>
          <div style={{ fontSize: 11, color: 'var(--gray-500)', marginBottom: 2 }}>échelle : {fmt(max)}</div>
          <div style={{ display: 'flex', alignItems: 'flex-end', gap: 4, height, borderBottom: `1px solid ${GRID}`,
                        backgroundImage: `linear-gradient(${GRID} 1px, transparent 1px)`, backgroundSize: `100% ${height / 4}px` }}>
            {data.map(d => (
              <div key={d.label} onMouseEnter={() => setHover(d.label)} onMouseLeave={() => setHover(null)}
                   style={{ flex: 1, height: '100%', display: 'flex', alignItems: 'flex-end', justifyContent: 'center', cursor: 'default' }}>
                <div style={{ width: '60%', maxWidth: 22, height: `${(d.value / max) * 100}%`, minHeight: d.value > 0 ? 2 : 0,
                              background: SERIES, borderRadius: '4px 4px 0 0',
                              opacity: hover && hover !== d.label ? 0.45 : 1 }} />
              </div>
            ))}
          </div>
          <div style={{ display: 'flex', gap: 4, marginTop: 4 }}>
            {data.map(d => (
              <div key={d.label} style={{ flex: 1, textAlign: 'center', fontSize: 11, color: 'var(--gray-500)' }}>{d.label}</div>
            ))}
          </div>
          {hover && (() => {
            const d = data.find(x => x.label === hover)
            return (
              <div style={{ position: 'absolute', top: 0, right: 0, background: 'var(--glass-strong)', border: `1px solid ${GRID}`,
                            borderRadius: 8, padding: '6px 10px', fontSize: 12, boxShadow: 'var(--shadow)' }}>
                <strong>{d.label}</strong> : {fmt(d.value)}{d.hint ? ` · ${d.hint}` : ''}
              </div>
            )
          })()}
        </div>
      )}
    </div>
  )
}
