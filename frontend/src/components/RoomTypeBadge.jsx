/**
 * SC-109 — Badge représentant le type d'une salle.
 */

const TYPE_CONFIG = {
  AMPHITHEATRE:  { label: 'Amphithéâtre',   icon: '🎭', bg: 'rgba(167,139,250,.16)', color: '#C4B5FD' },
  SALLE_TP:      { label: 'Salle TP',        icon: '🔬', bg: 'rgba(56,189,248,.16)', color: '#7DD3FC' },
  SALLE_COURS:   { label: 'Salle de cours',  icon: '📚', bg: 'rgba(74,222,128,.16)', color: '#86EFAC' },
  LABORATOIRE:   { label: 'Laboratoire',     icon: '🧪', bg: 'rgba(244,114,182,.16)', color: '#F9A8D4' },
  SALLE_REUNION: { label: 'Salle réunion',   icon: '🤝', bg: 'rgba(251,191,36,.16)', color: '#FCD34D' },
  BUREAU:        { label: 'Bureau',          icon: '🖥️', bg: 'rgba(56,189,248,.16)', color: '#7DD3FC' },
  AUTRE:         { label: 'Autre',           icon: '📦', bg: 'rgba(255,255,255,.06)', color: '#7DD3FC' },
}

export default function RoomTypeBadge({ type }) {
  const config = TYPE_CONFIG[type] ?? { label: type, icon: '📦', bg: 'rgba(255,255,255,.06)', color: '#7DD3FC' }

  return (
    <span style={{
      display: 'inline-flex',
      alignItems: 'center',
      gap: 4,
      padding: '3px 10px',
      borderRadius: 20,
      fontSize: 12,
      fontWeight: 600,
      background: config.bg,
      color: config.color,
      whiteSpace: 'nowrap',
    }}>
      <span style={{ fontSize: 11 }}>{config.icon}</span>
      {config.label}
    </span>
  )
}
