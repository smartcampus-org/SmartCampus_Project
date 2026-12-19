import { useState, useEffect, useCallback } from 'react'
import { Link } from 'react-router-dom'
import Navbar from '../components/Navbar'
import { roomAPI, buildingAPI, equipmentAPI } from '../services/api'

// ── Constantes ────────────────────────────────────────────────────────────────

const TYPE_OPTIONS = [
  'MULTIMEDIA', 'MOBILIER', 'CLIMATISATION', 'INFORMATIQUE',
  'AUDIOVISUEL', 'SECURITE', 'AUTRE',
]

// ── Badge état ────────────────────────────────────────────────────────────────

function EqBadge({ functional }) {
  return (
    <span style={{
      fontSize: 11, fontWeight: 700, padding: '2px 10px', borderRadius: 20,
      background: functional ? 'rgba(74,222,128,.16)' : 'rgba(248,113,113,.16)',
      color:      functional ? '#86EFAC' : '#FCA5A5',
    }}>
      {functional ? '✅ OK' : '❌ HS'}
    </span>
  )
}

// ── Composant principal ───────────────────────────────────────────────────────

export default function Equipements() {

  // ── Données ──────────────────────────────────────────────────────────────
  const [buildings,    setBuildings]    = useState([])
  const [rooms,        setRooms]        = useState([])       // toutes les salles
  const [allEquipments, setAllEquipments] = useState([])    // tous les équipements (état par défaut)
  const [equipments,   setEquipments]   = useState([])      // équipements de la salle sélectionnée

  const [loadingInit,  setLoadingInit]  = useState(true)    // chargement initial
  const [loadingRooms, setLoadingRooms] = useState(false)
  const [loadingEq,    setLoadingEq]    = useState(false)
  const [errorEq,      setErrorEq]      = useState('')

  // ── Sélection bâtiment / salle ───────────────────────────────────────────
  const [filterBuilding, setFilterBuilding] = useState('')
  const [filterRoom,     setFilterRoom]     = useState('')
  const [selectedRoom,   setSelectedRoom]   = useState(null)

  // ── Filtres affichage ────────────────────────────────────────────────────
  const [filterType,  setFilterType]  = useState('')
  const [filterState, setFilterState] = useState('')

  // ── Formulaire ───────────────────────────────────────────────────────────
  const [showForm, setShowForm] = useState(false)
  const [editId,   setEditId]   = useState(null)
  const [form,     setForm]     = useState({ name: '', type: '', quantity: 1, functional: true, notes: '' })
  const [formErr,  setFormErr]  = useState({})
  const [saving,   setSaving]   = useState(false)
  const [msg,      setMsg]      = useState({ text: '', ok: true })

  // ── Chargement initial : bâtiments + toutes les salles + tous les équipements
  useEffect(() => {
    const init = async () => {
      setLoadingInit(true)
      try {
        // 1. Charger les bâtiments
        const bRes = await buildingAPI.findAll()
        setBuildings(bRes.data)

        // 2. Charger toutes les salles (jusqu'à 200)
        const rRes = await roomAPI.findAll({ page: 0, size: 200 })
        const allRooms = rRes.data.content || []
        setRooms(allRooms)

        // 3. Charger les équipements de chaque salle en parallèle
        const eqPromises = allRooms.map(r =>
          equipmentAPI.findByRoom(r.id)
            .then(res => res.data.map(eq => ({
              ...eq,
              roomNumber:   r.roomNumber,
              roomName:     r.name,
              roomId:       r.id,
              buildingName: r.buildingName,
            })))
            .catch(() => [])
        )
        const results = await Promise.all(eqPromises)
        setAllEquipments(results.flat())
      } catch {
        setErrorEq('Impossible de charger les équipements.')
      } finally {
        setLoadingInit(false)
      }
    }
    init()
  }, [])

  // ── Chargement salles quand le bâtiment change ────────────────────────────
  useEffect(() => {
    setSelectedRoom(null)
    setFilterRoom('')
    setEquipments([])
    if (!filterBuilding) return

    setLoadingRooms(true)
    roomAPI.search({ buildingId: filterBuilding, page: 0, size: 100 })
      .then(r => setRooms(r.data.content))
      .catch(() => {})
      .finally(() => setLoadingRooms(false))
  }, [filterBuilding])

  // ── Chargement équipements quand la salle change ──────────────────────────
  const loadEquipments = useCallback(async (roomId) => {
    if (!roomId) { setEquipments([]); return }
    setLoadingEq(true)
    setErrorEq('')
    try {
      const r = await equipmentAPI.findByRoom(roomId)
      setEquipments(r.data)
    } catch {
      setErrorEq('Impossible de charger les équipements de cette salle.')
    } finally {
      setLoadingEq(false)
    }
  }, [])

  useEffect(() => {
    const room = rooms.find(r => String(r.id) === String(filterRoom))
    setSelectedRoom(room || null)
    if (filterRoom) {
      loadEquipments(filterRoom)
    } else {
      setEquipments([])
    }
    setShowForm(false)
    setEditId(null)
  }, [filterRoom, rooms, loadEquipments])

  // ── Recalcul allEquipments après ajout/modif/suppression ─────────────────
  const refreshAll = useCallback(async () => {
    // Recharge silencieusement toutes les salles
    try {
      const rRes = await roomAPI.findAll({ page: 0, size: 200 })
      const allRooms = rRes.data.content || []
      const eqPromises = allRooms.map(r =>
        equipmentAPI.findByRoom(r.id)
          .then(res => res.data.map(eq => ({
            ...eq,
            roomNumber:   r.roomNumber,
            roomName:     r.name,
            roomId:       r.id,
            buildingName: r.buildingName,
          })))
          .catch(() => [])
      )
      const results = await Promise.all(eqPromises)
      setAllEquipments(results.flat())
    } catch { /* silencieux */ }
  }, [])

  // ── Source d'équipements affichée ─────────────────────────────────────────
  // Si une salle est sélectionnée → équipements de cette salle
  // Sinon → tous les équipements (état par défaut)
  const sourceEquipments = selectedRoom ? equipments : allEquipments

  // ── Application des filtres type + état ───────────────────────────────────
  const filtered = sourceEquipments.filter(e => {
    if (filterType  && e.type !== filterType)                 return false
    if (filterState && String(e.functional) !== filterState)  return false
    return true
  })

  // ── Notifications ─────────────────────────────────────────────────────────
  const notify = (text, ok = true) => {
    setMsg({ text, ok })
    setTimeout(() => setMsg({ text: '', ok: true }), 3500)
  }

  // ── Formulaire ───────────────────────────────────────────────────────────
  const openCreate = () => {
    setEditId(null)
    setForm({ name: '', type: '', quantity: 1, functional: true, notes: '' })
    setFormErr({})
    setShowForm(true)
  }

  const openEdit = eq => {
    setEditId(eq.id)
    setForm({ name: eq.name, type: eq.type, quantity: eq.quantity,
              functional: eq.functional, notes: eq.notes || '' })
    setFormErr({})
    setShowForm(true)
  }

  const handleSubmit = async e => {
    e.preventDefault()
    const errs = {}
    if (!form.name.trim()) errs.name = 'Le nom est obligatoire'
    if (!form.type.trim()) errs.type = 'Le type est obligatoire'
    if (form.quantity < 1) errs.quantity = 'Min. 1'
    if (Object.keys(errs).length) { setFormErr(errs); return }

    setSaving(true)
    const targetRoomId = selectedRoom?.id
    try {
      if (editId) {
        await equipmentAPI.update(targetRoomId, editId, { ...form, quantity: parseInt(form.quantity) })
        notify('Équipement modifié avec succès.')
      } else {
        await equipmentAPI.create(targetRoomId, { ...form, quantity: parseInt(form.quantity) })
        notify('Équipement ajouté avec succès.')
      }
      setShowForm(false)
      setEditId(null)
      loadEquipments(targetRoomId)
      refreshAll()
    } catch (err) {
      notify(err.response?.data?.message || 'Erreur lors de l\'enregistrement.', false)
    } finally {
      setSaving(false)
    }
  }

  const handleDelete = async eq => {
    if (!window.confirm(`Supprimer « ${eq.name} » ?`)) return
    const roomId = eq.roomId || selectedRoom?.id
    try {
      await equipmentAPI.remove(roomId, eq.id)
      notify('Équipement supprimé.')
      if (selectedRoom) loadEquipments(selectedRoom.id)
      refreshAll()
    } catch (err) {
      notify(err.response?.data?.message || 'Suppression impossible.', false)
    }
  }

  // ─────────────────────────────────────────────────────────────────────────
  return (
    <div style={{ minHeight: '100vh', background: 'rgba(56,189,248,.16)' }}>
      <Navbar />

      <main className="dashboard" style={{ maxWidth: 1100 }}>

        {/* En-tête */}
        <div style={{ marginBottom: 24 }}>
          <h1 style={{ fontSize: 26, fontWeight: 700, color: 'var(--gray-800)' }}>
            🖥️ Gestion des équipements
          </h1>
          <p style={{ color: 'var(--gray-400)', fontSize: 14, marginTop: 4 }}>
            Tous les équipements du campus sont affichés par défaut. Utilisez les filtres pour affiner.
          </p>
        </div>

        {/* Notification */}
        {msg.text && (
          <div className={`alert ${msg.ok ? 'alert-success' : 'alert-error'}`}
               style={{ marginBottom: 16 }}>
            {msg.text}
          </div>
        )}

        {/* Filtres ─────────────────────────────────────────────────────── */}
        <div className="profile-card" style={{ padding: '20px 24px', marginBottom: 20 }}>
          <h2 style={{ marginBottom: 16 }}>🔍 Filtres</h2>
          <div style={{
            display: 'grid',
            gridTemplateColumns: 'repeat(auto-fit, minmax(170px, 1fr))',
            gap: 14,
            marginBottom: 14,
          }}>
            {/* Bâtiment */}
            <div className="form-group" style={{ marginBottom: 0 }}>
              <label>Bâtiment</label>
              <select value={filterBuilding}
                      onChange={e => { setFilterBuilding(e.target.value); setFilterRoom('') }}>
                <option value="">Tous les bâtiments</option>
                {buildings.map(b => (
                  <option key={b.id} value={b.id}>{b.name}</option>
                ))}
              </select>
            </div>

            {/* Salle */}
            <div className="form-group" style={{ marginBottom: 0 }}>
              <label>Salle</label>
              <select value={filterRoom}
                      onChange={e => setFilterRoom(e.target.value)}
                      disabled={loadingRooms}>
                <option value="">
                  {loadingRooms ? 'Chargement...' : 'Toutes les salles'}
                </option>
                {(filterBuilding
                  ? rooms
                  : rooms
                ).map(r => (
                  <option key={r.id} value={r.id}>
                    {r.roomNumber}{r.name ? ` — ${r.name}` : ''}
                  </option>
                ))}
              </select>
            </div>

            {/* Catégorie */}
            <div className="form-group" style={{ marginBottom: 0 }}>
              <label>Catégorie</label>
              <select value={filterType} onChange={e => setFilterType(e.target.value)}>
                <option value="">Toutes</option>
                {TYPE_OPTIONS.map(t => (
                  <option key={t} value={t}>{t}</option>
                ))}
              </select>
            </div>

            {/* État */}
            <div className="form-group" style={{ marginBottom: 0 }}>
              <label>État</label>
              <select value={filterState} onChange={e => setFilterState(e.target.value)}>
                <option value="">Tous</option>
                <option value="true">✅ Fonctionnel</option>
                <option value="false">❌ Hors service</option>
              </select>
            </div>
          </div>

          {/* Résumé salle sélectionnée + bouton réinitialiser */}
          <div style={{ display: 'flex', alignItems: 'center',
                        justifyContent: 'space-between', flexWrap: 'wrap', gap: 10 }}>
            {selectedRoom ? (
              <div style={{
                padding: '8px 14px', background: 'rgba(56,189,248,.16)',
                borderRadius: 8, fontSize: 13, color: '#7DD3FC', fontWeight: 500,
              }}>
                🚪 {selectedRoom.roomNumber}
                {selectedRoom.name ? ` — ${selectedRoom.name}` : ''} ·{' '}
                👥 {selectedRoom.capacity} places · 🏢 {selectedRoom.buildingName}
                <Link to={`/rooms/${selectedRoom.id}`}
                      style={{ marginLeft: 12, color: 'var(--primary)',
                               textDecoration: 'none', fontWeight: 600 }}>
                  Voir la fiche →
                </Link>
              </div>
            ) : (
              <span style={{ fontSize: 13, color: 'var(--gray-400)' }}>
                {loadingInit
                  ? 'Chargement de tous les équipements…'
                  : `${allEquipments.length} équipement${allEquipments.length !== 1 ? 's' : ''} au total`}
              </span>
            )}

            {(filterBuilding || filterRoom || filterType || filterState) && (
              <button
                className="btn btn-outline"
                style={{ width: 'auto', padding: '7px 14px', fontSize: 13 }}
                onClick={() => {
                  setFilterBuilding('')
                  setFilterRoom('')
                  setFilterType('')
                  setFilterState('')
                }}
              >
                ✕ Réinitialiser les filtres
              </button>
            )}
          </div>
        </div>

        {/* Bouton ajouter — visible uniquement si une salle est sélectionnée */}
        {selectedRoom && (
          <div style={{ display: 'flex', justifyContent: 'flex-end', marginBottom: 16 }}>
            <button className="btn btn-primary"
                    style={{ width: 'auto', padding: '10px 20px', fontSize: 14 }}
                    onClick={openCreate}>
              + Ajouter un équipement à {selectedRoom.roomNumber}
            </button>
          </div>
        )}

        {/* Formulaire */}
        {showForm && selectedRoom && (
          <div className="profile-card"
               style={{ marginBottom: 20, borderLeft: '4px solid var(--primary)' }}>
            <h2>{editId ? '✏️ Modifier l\'équipement' : `➕ Nouvel équipement — ${selectedRoom.roomNumber}`}</h2>
            <form onSubmit={handleSubmit}>
              <div style={{ display: 'grid',
                            gridTemplateColumns: 'repeat(auto-fit, minmax(180px, 1fr))',
                            gap: 14, marginBottom: 14 }}>
                <div className="form-group" style={{ marginBottom: 0 }}>
                  <label>Nom *</label>
                  <input placeholder="ex: Projecteur Epson"
                         value={form.name}
                         onChange={e => setForm({ ...form, name: e.target.value })}
                         className={formErr.name ? 'error' : ''} />
                  {formErr.name && <span className="error-text">{formErr.name}</span>}
                </div>
                <div className="form-group" style={{ marginBottom: 0 }}>
                  <label>Catégorie *</label>
                  <select value={form.type}
                          onChange={e => setForm({ ...form, type: e.target.value })}
                          className={formErr.type ? 'error' : ''}>
                    <option value="">— Choisir —</option>
                    {TYPE_OPTIONS.map(t => <option key={t} value={t}>{t}</option>)}
                  </select>
                  {formErr.type && <span className="error-text">{formErr.type}</span>}
                </div>
                <div className="form-group" style={{ marginBottom: 0 }}>
                  <label>Quantité *</label>
                  <input type="number" min="1" value={form.quantity}
                         onChange={e => setForm({ ...form, quantity: e.target.value })}
                         className={formErr.quantity ? 'error' : ''} />
                  {formErr.quantity && <span className="error-text">{formErr.quantity}</span>}
                </div>
                <div className="form-group" style={{ marginBottom: 0 }}>
                  <label>État</label>
                  <select value={form.functional}
                          onChange={e => setForm({ ...form, functional: e.target.value === 'true' })}>
                    <option value="true">✅ Fonctionnel</option>
                    <option value="false">❌ Hors service</option>
                  </select>
                </div>
              </div>
              <div className="form-group" style={{ marginBottom: 14 }}>
                <label>Notes (optionnel)</label>
                <input placeholder="Modèle, numéro de série…"
                       value={form.notes}
                       onChange={e => setForm({ ...form, notes: e.target.value })} />
              </div>
              <div style={{ display: 'flex', gap: 10 }}>
                <button type="submit" className="btn btn-primary"
                        style={{ width: 'auto', padding: '10px 24px' }}
                        disabled={saving}>
                  {saving && <span className="spinner" />}
                  {saving ? 'Enregistrement…' : (editId ? 'Modifier' : 'Ajouter')}
                </button>
                <button type="button" className="btn btn-outline"
                        style={{ width: 'auto', padding: '10px 24px' }}
                        onClick={() => { setShowForm(false); setEditId(null) }}>
                  Annuler
                </button>
              </div>
            </form>
          </div>
        )}

        {/* Tableau des équipements ─────────────────────────────────────── */}
        {errorEq && (
          <div className="alert alert-error" style={{ marginBottom: 16 }}>{errorEq}</div>
        )}

        {loadingInit || loadingEq ? (
          <div style={{ textAlign: 'center', padding: 60 }}>
            <div className="spinner" style={{ borderTopColor: 'var(--primary)',
                 borderColor: 'var(--gray-200)', width: 36, height: 36 }} />
            <p style={{ marginTop: 16, color: 'var(--gray-400)', fontSize: 14 }}>
              {loadingInit ? 'Chargement de tous les équipements…' : 'Chargement…'}
            </p>
          </div>
        ) : filtered.length === 0 ? (
          <div className="profile-card"
               style={{ textAlign: 'center', padding: 56, color: 'var(--gray-400)' }}>
            <div style={{ fontSize: 48, marginBottom: 12 }}>🖥️</div>
            <p style={{ fontSize: 15 }}>
              {sourceEquipments.length === 0
                ? 'Aucun équipement enregistré.'
                : 'Aucun équipement ne correspond aux filtres.'}
            </p>
            {selectedRoom && sourceEquipments.length === 0 && (
              <button className="btn btn-primary"
                      style={{ width: 'auto', padding: '10px 20px', marginTop: 16 }}
                      onClick={openCreate}>
                + Ajouter le premier équipement
              </button>
            )}
          </div>
        ) : (
          <div className="profile-card" style={{ padding: 0, overflow: 'hidden' }}>

            {/* En-tête tableau */}
            <div style={{
              display: 'grid',
              gridTemplateColumns: selectedRoom
                ? '2fr 1fr 70px 100px 1fr 100px'
                : '1.5fr 2fr 1fr 70px 100px 1fr 100px',
              padding: '12px 20px',
              background: 'var(--gray-100)',
              fontSize: 12, fontWeight: 600, color: 'var(--gray-600)',
              textTransform: 'uppercase', letterSpacing: '0.5px',
              borderBottom: '1px solid var(--gray-200)',
            }}>
              {!selectedRoom && <span>Salle</span>}
              <span>Nom</span>
              <span>Catégorie</span>
              <span>Qté</span>
              <span>État</span>
              <span>Notes</span>
              <span style={{ textAlign: 'right' }}>Actions</span>
            </div>

            {/* Lignes */}
            {filtered.map((eq, i) => (
              <div key={eq.id} style={{
                display: 'grid',
                gridTemplateColumns: selectedRoom
                  ? '2fr 1fr 70px 100px 1fr 100px'
                  : '1.5fr 2fr 1fr 70px 100px 1fr 100px',
                padding: '13px 20px',
                alignItems: 'center',
                borderBottom: i < filtered.length - 1
                  ? '1px solid var(--gray-200)' : 'none',
                background: i % 2 === 0 ? 'rgba(255,255,255,.07)' : 'rgba(255,255,255,.06)',
                transition: 'background 0.1s',
              }}
              onMouseOver={e => e.currentTarget.style.background='rgba(56,189,248,.16)'}
              onMouseOut={e =>  e.currentTarget.style.background = i % 2 === 0 ? 'rgba(255,255,255,.07)' : 'rgba(255,255,255,.06)'}
              >
                {/* Colonne salle — visible uniquement en mode "tous" */}
                {!selectedRoom && (
                  <span style={{ fontSize: 13 }}>
                    <span style={{ fontWeight: 600, color: 'var(--primary)' }}>
                      {eq.roomNumber}
                    </span>
                    {eq.roomName && (
                      <span style={{ color: 'var(--gray-400)', marginLeft: 4 }}>
                        — {eq.roomName}
                      </span>
                    )}
                    <br />
                    <span style={{ fontSize: 11, color: 'var(--gray-400)' }}>
                      🏢 {eq.buildingName}
                    </span>
                  </span>
                )}

                <span style={{ fontWeight: 600, fontSize: 14, color: 'var(--gray-800)' }}>
                  🖥️ {eq.name}
                </span>
                <span style={{ fontSize: 13, color: 'var(--gray-600)' }}>{eq.type}</span>
                <span style={{ fontSize: 14, fontWeight: 600 }}>×{eq.quantity}</span>
                <EqBadge functional={eq.functional} />
                <span style={{ fontSize: 12, color: 'var(--gray-400)',
                               overflow: 'hidden', textOverflow: 'ellipsis',
                               whiteSpace: 'nowrap' }}>
                  {eq.notes || '—'}
                </span>
                <div style={{ display: 'flex', gap: 6, justifyContent: 'flex-end' }}>
                  {/* Modifier uniquement si salle sélectionnée (on connaît le roomId) */}
                  <button className="btn btn-outline"
                          style={{ width: 'auto', padding: '5px 10px', fontSize: 12 }}
                          onClick={() => {
                            // Si en mode "tous", sélectionner d'abord la salle
                            if (!selectedRoom) {
                              setFilterRoom(String(eq.roomId))
                            }
                            openEdit(eq)
                          }}>
                    ✏️
                  </button>
                  <button className="btn btn-danger"
                          style={{ width: 'auto', padding: '5px 10px', fontSize: 12 }}
                          onClick={() => handleDelete(eq)}>
                    🗑️
                  </button>
                </div>
              </div>
            ))}

            {/* Pied */}
            <div style={{
              padding: '10px 20px',
              background: 'var(--gray-100)',
              fontSize: 12, color: 'var(--gray-400)',
              borderTop: '1px solid var(--gray-200)',
            }}>
              {filtered.length} équipement{filtered.length !== 1 ? 's' : ''}
              {(filterType || filterState)
                ? ` filtrés sur ${sourceEquipments.length} au total`
                : ' au total'}
            </div>
          </div>
        )}

      </main>
    </div>
  )
}
