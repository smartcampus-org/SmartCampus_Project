import { useState, useEffect, useCallback } from 'react'
import { Link } from 'react-router-dom'
import Navbar from '../components/Navbar'
import Pagination from '../components/Pagination'
import AddUserModal from '../components/AddUserModal'
import { adminAPI } from '../services/api'
import { ROLE_LABELS, Pill, formatDateTime } from '../utils/labels'

/**
 * Sprint 4 — ADMIN — Liste des utilisateurs (RM-ADM-01) : recherche, filtres rôle et état.
 * RM-AUTH-03 — L'Admin est le seul à créer des comptes (bouton « Ajouter un utilisateur »).
 */
const PAGE_SIZE = 20

export function AccountStateBadge({ user }) {
  if (!user.enabled) return <Pill bg="rgba(255,255,255,.06)" color="#CBD5E1">Désactivé</Pill>
  if (user.locked)   return <Pill bg="rgba(248,113,113,.16)" color="#FCA5A5">🔒 Verrouillé</Pill>
  return <Pill bg="rgba(74,222,128,.16)" color="#86EFAC">Actif</Pill>
}

export default function AdminUsers() {
  const [items,      setItems]      = useState([])
  const [q,          setQ]          = useState('')
  const [query,      setQuery]      = useState('')
  const [role,       setRole]       = useState('')
  // Sprint 5 — filtre initial depuis le tableau de bord (?state=VERROUILLE)
  const [state,      setState]      = useState(() => new URLSearchParams(window.location.search).get('state') || '')
  const [page,       setPage]       = useState(0)
  const [totalPages, setTotalPages] = useState(0)
  const [totalItems, setTotalItems] = useState(0)
  const [loading,    setLoading]    = useState(true)
  const [error,      setError]      = useState(null)
  const [showAdd,    setShowAdd]    = useState(false)
  const [created,    setCreated]    = useState(null)

  const load = useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      const r = await adminAPI.getUsers({
        q: query || undefined, role: role || undefined, state: state || undefined, page, size: PAGE_SIZE,
      })
      setItems(r.data.content)
      setTotalPages(r.data.totalPages)
      setTotalItems(r.data.totalElements)
    } catch (err) {
      if (err.response?.status !== 401) setError('Impossible de charger les utilisateurs.')
    } finally {
      setLoading(false)
    }
  }, [query, role, state, page])

  useEffect(() => { load() }, [load])

  const search = (e) => { e.preventDefault(); setPage(0); setQuery(q.trim()) }
  const field = { padding: '8px 12px', borderRadius: 8, border: '1px solid var(--gray-300)', fontSize: 14 }

  return (
    <div style={{ minHeight: '100vh', background: 'rgba(56,189,248,.16)' }}>
      <Navbar />
      <main className="dashboard">
        <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 12, flexWrap: 'wrap', marginBottom: 16 }}>
          <h1 style={{ fontSize: 24, fontWeight: 800, margin: 0 }}>👥 Utilisateurs</h1>
          <button className="btn btn-primary" style={{ width: 'auto', padding: '10px 20px', fontSize: 14 }}
                  onClick={() => { setCreated(null); setShowAdd(true) }}>
            ➕ Ajouter un utilisateur
          </button>
        </div>

        {created && (
          <div className="alert alert-success">
            ✅ Compte créé pour <strong>{created.firstName} {created.lastName}</strong> ({created.email},{' '}
            {ROLE_LABELS[created.role] || created.role}). Un lien d'activation a été envoyé à cette adresse.{' '}
            <Link to={`/admin/users/${created.id}`} style={{ color: 'inherit', fontWeight: 600 }}>Voir la fiche →</Link>
          </div>
        )}

        <form onSubmit={search} className="profile-card" style={{ display: 'flex', gap: 10, flexWrap: 'wrap', alignItems: 'center', padding: 16, marginBottom: 16 }}>
          <input value={q} onChange={e => setQ(e.target.value)} placeholder="Nom ou email" style={{ ...field, flex: '1 1 220px' }} />
          <select value={role} onChange={e => { setPage(0); setRole(e.target.value) }} style={field}>
            <option value="">Tous les rôles</option>
            {Object.entries(ROLE_LABELS).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
          </select>
          <select value={state} onChange={e => { setPage(0); setState(e.target.value) }} style={field}>
            <option value="">Tous les états</option>
            <option value="ACTIF">Actifs</option>
            <option value="VERROUILLE">Verrouillés</option>
            <option value="DESACTIVE">Désactivés</option>
          </select>
          <button className="btn btn-primary" style={{ width: 'auto', padding: '8px 18px', fontSize: 14 }}>Rechercher</button>
        </form>

        {error && <div className="alert alert-error">{error}</div>}

        <div className="profile-card" style={{ padding: 0, overflowX: 'auto', marginBottom: 16 }}>
          <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: 14 }}>
            <thead>
              <tr style={{ background: 'var(--gray-100)', textAlign: 'left' }}>
                <th style={{ padding: '10px 14px' }}>Nom</th>
                <th style={{ padding: '10px 14px' }}>Email</th>
                <th style={{ padding: '10px 14px' }}>Rôle</th>
                <th style={{ padding: '10px 14px' }}>État</th>
                <th style={{ padding: '10px 14px' }}>Dernière connexion</th>
              </tr>
            </thead>
            <tbody>
              {loading && (
                <tr><td colSpan={5} style={{ padding: 24, textAlign: 'center', color: 'var(--gray-400)' }}>Chargement…</td></tr>
              )}
              {!loading && items.length === 0 && (
                <tr><td colSpan={5} style={{ padding: 24, textAlign: 'center', color: 'var(--gray-500)' }}>Aucun utilisateur.</td></tr>
              )}
              {!loading && items.map(u => (
                <tr key={u.id} style={{ borderTop: '1px solid var(--gray-100)' }}>
                  <td style={{ padding: '10px 14px' }}>
                    <Link to={`/admin/users/${u.id}`} style={{ color: 'var(--primary)', fontWeight: 600, textDecoration: 'none' }}>
                      {u.firstName} {u.lastName}
                    </Link>
                  </td>
                  <td style={{ padding: '10px 14px', color: 'var(--gray-600)' }}>{u.email}</td>
                  <td style={{ padding: '10px 14px' }}>{ROLE_LABELS[u.role] || u.role}</td>
                  <td style={{ padding: '10px 14px' }}><AccountStateBadge user={u} /></td>
                  <td style={{ padding: '10px 14px', color: 'var(--gray-500)' }}>{formatDateTime(u.lastLoginAt)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>

        {totalPages > 1 && (
          <Pagination page={page} totalPages={totalPages} totalItems={totalItems} pageSize={PAGE_SIZE} onPageChange={setPage} />
        )}
      </main>

      <AddUserModal
        isOpen={showAdd}
        onClose={() => setShowAdd(false)}
        onCreated={user => { setShowAdd(false); setCreated(user); setPage(0); setQuery(''); setQ(''); load() }}
      />
    </div>
  )
}
