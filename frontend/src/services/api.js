import axios from 'axios'

const api = axios.create({
  baseURL: '/api',
  headers: { 'Content-Type': 'application/json' }
})

// Injecte le token JWT automatiquement
api.interceptors.request.use(config => {
  const token = localStorage.getItem('token')
  if (token) config.headers.Authorization = `Bearer ${token}`
  return config
})

// Redirige vers login si 401
api.interceptors.response.use(
  res => res,
  err => {
    if (err.response?.status === 401) {
      localStorage.removeItem('token')
      localStorage.removeItem('user')
      window.location.href = '/login'
    }
    return Promise.reject(err)
  }
)

export const authAPI = {
  login: (data) => api.post('/auth/login', data),
  logout: () => api.post('/auth/logout'),
  register: (data) => api.post('/auth/register', data),
  forgotPassword: (data) => api.post('/auth/forgot-password', data),
  resetPassword: (data) => api.post('/auth/reset-password', data),
}

export const userAPI = {
  getProfile: () => api.get('/user/profile'),
  changePassword: (data) => api.put('/user/password', data),
}

export const adminAPI = {
  test: () => api.get('/admin/test'),
}

export const etudiantAPI = {
  test: () => api.get('/etudiant/test'),
}

export const personnelAPI = {
  test: () => api.get('/personnel/test'),
}

export const professeurAPI = {
  test: () => api.get('/professeur/test'),
}

// ── Sprint 2 — Salles ──────────────────────────────────────
export const roomAPI = {
  findAll:        (params) => api.get('/rooms', { params }),
  search:         (params) => api.get('/rooms/search', { params }),
  findById:       (id)     => api.get(`/rooms/${id}`),
  findAvailable:  ()       => api.get('/rooms/available'),
  getStats:       ()       => api.get('/rooms/stats'),
  create:         (data)   => api.post('/rooms', data),
  update:         (id, data) => api.put(`/rooms/${id}`, data),
  remove:         (id)     => api.delete(`/rooms/${id}`),
  changeStatus:   (id, data) => api.patch(`/rooms/${id}/status`, data),
  statusHistory:  (id, params) => api.get(`/rooms/${id}/status-history`, { params }),
  exportCsv:      ()       => api.get('/rooms/export', { responseType: 'blob' }),
}

// ── Sprint 2 — Bâtiments ──────────────────────────────────
export const buildingAPI = {
  findAll:  ()         => api.get('/buildings'),
  findById: (id)       => api.get(`/buildings/${id}`),
  create:   (data)     => api.post('/buildings', data),
  update:   (id, data) => api.put(`/buildings/${id}`, data),
  remove:   (id)       => api.delete(`/buildings/${id}`),
}

// ── Sprint 2 — Équipements ────────────────────────────────
export const equipmentAPI = {
  findByRoom: (roomId)             => api.get(`/rooms/${roomId}/equipments`),
  create:     (roomId, data)       => api.post(`/rooms/${roomId}/equipments`, data),
  update:     (roomId, id, data)   => api.put(`/rooms/${roomId}/equipments/${id}`, data),
  remove:     (roomId, id)         => api.delete(`/rooms/${roomId}/equipments/${id}`),
}

// ── Sprint 3 — Réservations (SC-123 / SC-124 / SC-126 / SC-127 / SC-128) ─
export const bookingAPI = {
  /**
   * SC-124 — Mes réservations (passées et futures).
   * @param {Object} params - { status?, page?, size?, sort? }
   */
  getMyBookings: (params) => api.get('/bookings/my', { params }),

  /**
   * SC-128 — Historique des réservations terminées.
   * @param {Object} params - { fromDate?, toDate?, roomName?, page?, size? }
   */
  getMyHistory: (params) => api.get('/bookings/history', { params }),

  /**
   * SC-123 — Créer une réservation.
   * @param {Object} data - { roomId, startTime, endTime, reason? }
   */
  create: (data) => api.post('/bookings', data),

  /**
   * SC-126 — Annuler une réservation future.
   * @param {number} id - identifiant de la réservation
   */
  cancel: (id) => api.patch(`/bookings/${id}/cancel`),

  /**
   * SC-127 — Vérifier la disponibilité d'un créneau sans créer de réservation.
   * Ignore les réservations ANNULEE, vérifie EN_ATTENTE et CONFIRMEE.
   */
  checkAvailability: (roomId, startTime, endTime) =>
    api.get('/bookings/check-availability', { params: { roomId, startTime, endTime } }),
}

export default api
