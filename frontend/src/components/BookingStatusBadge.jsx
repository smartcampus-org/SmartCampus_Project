/**
 * SC-124 — Badge coloré représentant le statut d'une réservation.
 * Utilisé dans la liste "Mes réservations".
 */

const BOOKING_STATUS_CONFIG = {
  EN_ATTENTE: { label: 'En attente',  bg: 'rgba(251,191,36,.16)', color: '#FCD34D', dot: '#f59e0b' },
  CONFIRMEE:  { label: 'Confirmée',   bg: 'rgba(74,222,128,.16)', color: '#86EFAC', dot: '#10b981' },
  ANNULEE:    { label: 'Annulée',     bg: 'rgba(248,113,113,.16)', color: '#FCA5A5', dot: '#ef4444' },
  REFUSEE:    { label: 'Refusée',     bg: 'rgba(251,146,60,.18)', color: '#FDBA74', dot: '#b45309' },  // D3
  EXPIREE:    { label: 'Expirée',     bg: 'rgba(255,255,255,.06)', color: '#CBD5E1', dot: '#9ca3af' },  // D5
}

export default function BookingStatusBadge({ status, size = 'md' }) {
  const config = BOOKING_STATUS_CONFIG[status]
    ?? { label: status, bg: 'rgba(255,255,255,.06)', color: '#7DD3FC', dot: '#9ca3af' }

  const fontSize = size === 'sm' ? 11 : size === 'lg' ? 14 : 12
  const padding  = size === 'sm' ? '2px 8px' : size === 'lg' ? '6px 14px' : '3px 10px'
  const dotSize  = size === 'sm' ? 6 : size === 'lg' ? 10 : 7

  return (
    <span style={{
      display: 'inline-flex',
      alignItems: 'center',
      gap: 5,
      padding,
      borderRadius: 20,
      fontSize,
      fontWeight: 600,
      background: config.bg,
      color: config.color,
      whiteSpace: 'nowrap',
    }}>
      <span style={{
        width: dotSize,
        height: dotSize,
        borderRadius: '50%',
        background: config.dot,
        flexShrink: 0,
      }} />
      {config.label}
    </span>
  )
}
