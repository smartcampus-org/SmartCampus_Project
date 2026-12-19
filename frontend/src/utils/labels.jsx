/** Sprint 4 — Libellés partagés (signalements, comptes, dates). */

export const REPORT_CATEGORIES = {
  EQUIPEMENT:              '🖥️ Équipement',
  INFORMATIQUE_RESEAU:     '🌐 Informatique / réseau',
  ELECTRICITE:             '💡 Électricité',
  CHAUFFAGE_CLIMATISATION: '🌡️ Chauffage / climatisation',
  MOBILIER:                '🪑 Mobilier',
  PROPRETE:                '🧹 Propreté',
  SECURITE:                '🚨 Sécurité',
  AUTRE:                   '❓ Autre',
}

export const REPORT_STATUS = {
  OUVERT:   { label: 'Ouvert',   bg: 'rgba(248,113,113,.16)', color: '#FCA5A5' },
  EN_COURS: { label: 'En cours', bg: 'rgba(251,191,36,.16)', color: '#FCD34D' },
  RESOLU:   { label: 'Résolu',   bg: 'rgba(74,222,128,.16)', color: '#86EFAC' },
}

export const ROLE_LABELS = {
  ETUDIANT:   'Étudiant',
  PROFESSEUR: 'Professeur',
  PERSONNEL:  'Personnel',
  ADMIN:      'Admin',
}

export function formatDateTime(iso) {
  if (!iso) return '—'
  return new Date(iso).toLocaleString('fr-FR', {
    day: '2-digit', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit',
  })
}

/** « il y a 5 min », « il y a 2 h », sinon la date. */
export function timeAgo(iso) {
  if (!iso) return ''
  const diff = (Date.now() - new Date(iso).getTime()) / 1000
  if (diff < 60) return "à l'instant"
  if (diff < 3600) return `il y a ${Math.floor(diff / 60)} min`
  if (diff < 86400) return `il y a ${Math.floor(diff / 3600)} h`
  if (diff < 7 * 86400) return `il y a ${Math.floor(diff / 86400)} j`
  return formatDateTime(iso)
}

export function Pill({ bg, color, children }) {
  return (
    <span style={{ background: bg, color, padding: '3px 10px', borderRadius: 12, fontSize: 12, fontWeight: 700, whiteSpace: 'nowrap' }}>
      {children}
    </span>
  )
}

/** Télécharge un Blob reçu d'axios. */
export function downloadBlob(data, filename) {
  const url = window.URL.createObjectURL(new Blob([data]))
  const a = document.createElement('a')
  a.href = url
  a.download = filename
  a.click()
  window.URL.revokeObjectURL(url)
}
