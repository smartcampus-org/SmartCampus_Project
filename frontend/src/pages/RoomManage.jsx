import { useState, useEffect } from 'react'
import { useParams, useNavigate, Link } from 'react-router-dom'
import Navbar from '../components/Navbar'
import { roomAPI, buildingAPI } from '../services/api'

const TYPES = [
  ['AMPHITHEATRE', 'Amphithéâtre'],
  ['SALLE_TP', 'Salle TP'],
  ['SALLE_COURS', 'Salle de cours'],
  ['LABORATOIRE', 'Laboratoire'],
  ['SALLE_REUNION', 'Salle de réunion'],
  ['BUREAU', 'Bureau'],
  ['AUTRE', 'Autre'],
]

// D1 — OCCUPEE est calculé à partir des réservations, il ne se saisit pas
const STATUSES = [
  ['DISPONIBLE', 'Disponible'],
  ['EN_MAINTENANCE', 'En maintenance'],
  ['DESACTIVEE', 'Désactivée'],
]

export default function RoomManage() {
  const { id } = useParams()          // undefined = création, valeur = modification
  const isEdit = Boolean(id)
  const navigate = useNavigate()

  const [buildings, setBuildings] = useState([])
  const [form, setForm] = useState({
    roomNumber: '', name: '', buildingId: '', floor: 0,
    capacity: 1, type: 'SALLE_COURS', status: 'DISPONIBLE', description: ''
  })
  const [errors,  setErrors]  = useState({})
  const [loading, setLoading] = useState(false)
  const [fetching, setFetching] = useState(isEdit)

  useEffect(() => {
    buildingAPI.findAll().then(r => setBuildings(r.data)).catch(() => {})
    if (isEdit) {
      roomAPI.findById(id)
        .then(r => {
          const room = r.data
          setForm({
            roomNumber:  room.roomNumber  || '',
            name:        room.name        || '',
            buildingId:  room.building?.id || '',
            floor:       room.floor       ?? 0,
            capacity:    room.capacity    || 1,
            type:        room.type        || 'SALLE_COURS',
            status:      room.status      || 'DISPONIBLE',
            description: room.description || '',
          })
        })
        .catch(() => navigate('/rooms'))
        .finally(() => setFetching(false))
    }
  }, [id])

  const handleChange = e => {
    const { name, value } = e.target
    setForm(f => ({ ...f, [name]: value }))
    setErrors(errs => ({ ...errs, [name]: '' }))
  }

  const handleSubmit = async e => {
    e.preventDefault()
    setLoading(true)
    setErrors({})
    const payload = {
      ...form,
      buildingId:  parseInt(form.buildingId),
      floor:       parseInt(form.floor),
      capacity:    parseInt(form.capacity),
    }
    try {
      if (isEdit) {
        await roomAPI.update(id, payload)
      } else {
        await roomAPI.create(payload)
      }
      navigate('/rooms')
    } catch (err) {
      const data = err.response?.data
      if (typeof data === 'object' && !data.message) {
        setErrors(data)
      } else {
        setErrors({ general: data?.message || 'Une erreur est survenue.' })
      }
    } finally {
      setLoading(false)
    }
  }

  if (fetching) return (
    <div style={{ minHeight: '100vh', background: 'rgba(56,189,248,.16)' }}>
      <Navbar />
      <div style={{ textAlign: 'center', padding: 80 }}>
        <div className="spinner" style={{ borderTopColor: 'var(--primary)', borderColor: 'var(--gray-200)', width: 36, height: 36 }} />
      </div>
    </div>
  )

  return (
    <div style={{ minHeight: '100vh', background: 'rgba(56,189,248,.16)' }}>
      <Navbar />
      <main className="dashboard" style={{ maxWidth: 700 }}>

        <div style={{ marginBottom: 20 }}>
          <Link to="/rooms" style={{ color: 'var(--primary)', fontSize: 14, textDecoration: 'none' }}>
            ← Retour au catalogue
          </Link>
        </div>

        <div className="profile-card">
          <h2>{isEdit ? '✏️ Modifier la salle' : '➕ Nouvelle salle'}</h2>

          {errors.general && <div className="alert alert-error">{errors.general}</div>}

          <form onSubmit={handleSubmit}>
            <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 16 }}>

              <div className="form-group">
                <label>Numéro de salle *</label>
                <input name="roomNumber" placeholder="ex: A101" value={form.roomNumber} onChange={handleChange} required className={errors.roomNumber ? 'error' : ''} />
                {errors.roomNumber && <span className="error-text">{errors.roomNumber}</span>}
              </div>

              <div className="form-group">
                <label>Nom (optionnel)</label>
                <input name="name" placeholder="ex: Amphithéâtre principal" value={form.name} onChange={handleChange} />
              </div>

              <div className="form-group">
                <label>Bâtiment *</label>
                <select name="buildingId" value={form.buildingId} onChange={handleChange} required className={errors.buildingId ? 'error' : ''}>
                  <option value="">— Choisir un bâtiment —</option>
                  {buildings.map(b => <option key={b.id} value={b.id}>{b.name}</option>)}
                </select>
                {errors.buildingId && <span className="error-text">{errors.buildingId}</span>}
              </div>

              <div className="form-group">
                <label>Étage</label>
                <input type="number" name="floor" min="0" value={form.floor} onChange={handleChange} />
              </div>

              <div className="form-group">
                <label>Capacité (places) *</label>
                <input type="number" name="capacity" min="1" value={form.capacity} onChange={handleChange} required className={errors.capacity ? 'error' : ''} />
                {errors.capacity && <span className="error-text">{errors.capacity}</span>}
              </div>

              <div className="form-group">
                <label>Type de salle *</label>
                <select name="type" value={form.type} onChange={handleChange} required>
                  {TYPES.map(([v, l]) => <option key={v} value={v}>{l}</option>)}
                </select>
              </div>

              {/* RG-PERS-03 — en modification, le statut se change depuis la fiche de la salle
                  (« Changer le statut ») pour respecter les règles et l'historique */}
              {!isEdit && (
                <div className="form-group">
                  <label>Statut initial</label>
                  <select name="status" value={form.status} onChange={handleChange}>
                    {STATUSES.map(([v, l]) => <option key={v} value={v}>{l}</option>)}
                  </select>
                </div>
              )}

            </div>

            <div className="form-group">
              <label>Description (optionnel)</label>
              <textarea
                name="description"
                placeholder="Remarques, équipements spéciaux..."
                value={form.description}
                onChange={handleChange}
                style={{ width: '100%', padding: '12px 16px', border: '1.5px solid var(--gray-200)', borderRadius: 8, fontSize: 15, resize: 'vertical', minHeight: 80, fontFamily: 'inherit' }}
              />
            </div>

            <div style={{ display: 'flex', gap: 10 }}>
              <button type="submit" className="btn btn-primary" style={{ width: 'auto', padding: '12px 28px' }} disabled={loading}>
                {loading && <span className="spinner" />}
                {loading ? 'Enregistrement...' : (isEdit ? 'Modifier la salle' : 'Créer la salle')}
              </button>
              <Link to="/rooms">
                <button type="button" className="btn btn-outline" style={{ width: 'auto', padding: '12px 28px' }}>Annuler</button>
              </Link>
            </div>
          </form>
        </div>
      </main>
    </div>
  )
}

