import { useState, useEffect } from 'react'
import { useNavigate } from 'react-router-dom'
import Navbar from '../components/Navbar'
import { buildingAPI } from '../services/api'

export default function Buildings() {
  const navigate = useNavigate()
  const user = (() => { try { return JSON.parse(localStorage.getItem('user')) } catch { return null } })()
  // D7 — seul le Personnel gère le catalogue
  const isAdmin = user?.role === 'PERSONNEL'

  const [buildings, setBuildings] = useState([])
  const [loading,   setLoading]   = useState(true)
  const [msg,       setMsg]       = useState({ text: '', type: '' })

  // Formulaire
  const [showForm, setShowForm] = useState(false)
  const [editId,   setEditId]   = useState(null)
  const [form,     setForm]     = useState({ name: '', address: '', floors: 0 })
  const [errors,   setErrors]   = useState({})
  const [saving,   setSaving]   = useState(false)

  useEffect(() => { load() }, [])

  const load = async () => {
    setLoading(true)
    try {
      const r = await buildingAPI.findAll()
      setBuildings(r.data)
    } catch {
      setMsg({ text: 'Impossible de charger les bâtiments.', type: 'error' })
    } finally {
      setLoading(false)
    }
  }

  const notify = (text, type = 'success') => {
    setMsg({ text, type })
    setTimeout(() => setMsg({ text: '', type: '' }), 3500)
  }

  const openCreate = () => {
    setEditId(null)
    setForm({ name: '', address: '', floors: 0 })
    setErrors({})
    setShowForm(true)
  }

  const openEdit = b => {
    setEditId(b.id)
    setForm({ name: b.name, address: b.address || '', floors: b.floors })
    setErrors({})
    setShowForm(true)
  }

  const handleSubmit = async e => {
    e.preventDefault()
    setSaving(true)
    setErrors({})
    const payload = { ...form, floors: parseInt(form.floors) }
    try {
      if (editId) {
        await buildingAPI.update(editId, payload)
        notify('Bâtiment modifié avec succès.')
      } else {
        await buildingAPI.create(payload)
        notify('Bâtiment créé avec succès.')
      }
      setShowForm(false)
      load()
    } catch (err) {
      const data = err.response?.data
      if (typeof data === 'object' && !data.message) {
        setErrors(data)
      } else {
        setErrors({ general: data?.message || 'Une erreur est survenue.' })
      }
    } finally {
      setSaving(false)
    }
  }

  const handleDelete = async (id, name) => {
    if (!window.confirm(`Supprimer le bâtiment « ${name} » et toutes ses salles ?`)) return
    try {
      await buildingAPI.remove(id)
      notify('Bâtiment supprimé.')
      load()
    } catch (err) {
      notify(err.response?.data?.message || 'Suppression impossible.', 'error')
    }
  }

  return (
    <div style={{ minHeight: '100vh', background: 'rgba(56,189,248,.16)' }}>
      <Navbar />
      <main className="dashboard" style={{ maxWidth: 800 }}>

        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 24, flexWrap: 'wrap', gap: 12 }}>
          <div>
            <h1 style={{ fontSize: 26, fontWeight: 700, color: 'var(--gray-800)' }}>🏢 Bâtiments</h1>
            <p style={{ color: 'var(--gray-400)', fontSize: 14, marginTop: 4 }}>{buildings.length} bâtiment{buildings.length !== 1 ? 's' : ''}</p>
          </div>
          {isAdmin && (
            <button className="btn btn-primary" onClick={openCreate} style={{ width: 'auto', padding: '9px 18px', fontSize: 14 }}>
              + Nouveau bâtiment
            </button>
          )}
        </div>

        {msg.text && (
          <div className={`alert alert-${msg.type === 'error' ? 'error' : 'success'}`} style={{ marginBottom: 16 }}>
            {msg.text}
          </div>
        )}

        {/* Formulaire création / modification */}
        {showForm && (
          <div className="profile-card" style={{ marginBottom: 20 }}>
            <h2>{editId ? '✏️ Modifier le bâtiment' : '➕ Nouveau bâtiment'}</h2>
            {errors.general && <div className="alert alert-error">{errors.general}</div>}
            <form onSubmit={handleSubmit}>
              <div style={{ display: 'grid', gridTemplateColumns: '2fr 2fr 1fr', gap: 12, marginBottom: 12 }}>
                <div className="form-group" style={{ marginBottom: 0 }}>
                  <label>Nom *</label>
                  <input placeholder="ex: Bâtiment A" value={form.name} onChange={e => setForm({ ...form, name: e.target.value })} required className={errors.name ? 'error' : ''} />
                  {errors.name && <span className="error-text">{errors.name}</span>}
                </div>
                <div className="form-group" style={{ marginBottom: 0 }}>
                  <label>Adresse</label>
                  <input placeholder="ex: Aile nord" value={form.address} onChange={e => setForm({ ...form, address: e.target.value })} />
                </div>
                <div className="form-group" style={{ marginBottom: 0 }}>
                  <label>Étages</label>
                  <input type="number" min="0" value={form.floors} onChange={e => setForm({ ...form, floors: e.target.value })} />
                </div>
              </div>
              <div style={{ display: 'flex', gap: 8 }}>
                <button type="submit" className="btn btn-primary" style={{ width: 'auto', padding: '9px 20px', fontSize: 14 }} disabled={saving}>
                  {saving && <span className="spinner" />}
                  {editId ? 'Modifier' : 'Créer'}
                </button>
                <button type="button" className="btn btn-outline" style={{ width: 'auto', padding: '9px 20px', fontSize: 14 }} onClick={() => setShowForm(false)}>
                  Annuler
                </button>
              </div>
            </form>
          </div>
        )}

        {/* Liste des bâtiments */}
        {loading ? (
          <div style={{ textAlign: 'center', padding: 60 }}>
            <div className="spinner" style={{ borderTopColor: 'var(--primary)', borderColor: 'var(--gray-200)', width: 36, height: 36 }} />
          </div>
        ) : buildings.length === 0 ? (
          <div className="profile-card" style={{ textAlign: 'center', padding: 48, color: 'var(--gray-400)' }}>
            <div style={{ fontSize: 48, marginBottom: 12 }}>🏢</div>
            <p>Aucun bâtiment enregistré.</p>
          </div>
        ) : (
          <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
            {buildings.map(b => (
              <div key={b.id} className="profile-card" style={{ padding: '20px 24px', marginBottom: 0, display: 'flex', alignItems: 'center', gap: 16, flexWrap: 'wrap' }}>
                <div style={{ flex: 1 }}>
                  <h3 style={{ fontSize: 16, fontWeight: 700 }}>{b.name}</h3>
                  <p style={{ fontSize: 13, color: 'var(--gray-400)', marginTop: 3 }}>
                    {b.address && `📍 ${b.address} · `}
                    {b.floors} étage{b.floors !== 1 ? 's' : ''} · {b.roomCount} salle{b.roomCount !== 1 ? 's' : ''}
                  </p>
                </div>
                <div style={{ display: 'flex', gap: 8 }}>
                  <button
                    onClick={() => navigate(`/rooms?buildingId=${b.id}`)}
                    className="btn btn-outline"
                    style={{ width: 'auto', padding: '7px 14px', fontSize: 13 }}
                  >
                    🚪 Voir les salles
                  </button>
                  {isAdmin && (
                    <>
                      <button onClick={() => openEdit(b)} className="btn btn-outline" style={{ width: 'auto', padding: '7px 12px', fontSize: 13 }}>✏️</button>
                      <button onClick={() => handleDelete(b.id, b.name)} className="btn btn-danger" style={{ width: 'auto', padding: '7px 12px', fontSize: 13 }}>🗑️</button>
                    </>
                  )}
                </div>
              </div>
            ))}
          </div>
        )}
      </main>
    </div>
  )
}
