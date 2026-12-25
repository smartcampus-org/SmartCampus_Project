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
    // Sprint 5 : un 401 sur /auth/* (mauvais mot de passe) reste sur la page pour afficher le message
    if (err.response?.status === 401 && !err.config?.url?.startsWith('/auth/')) {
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
  forgotPassword: (data) => api.post('/auth/forgot-password', data),
  resetPassword: (data) => api.post('/auth/reset-password', data),
  // Sprint 5 — D6 : confirmation de l'adresse d'un compte Admin ; domaines acceptés
  verifyEmail: (token) => api.post('/auth/verify-email', { token }),
  resendVerification: (email) => api.post('/auth/resend-verification', { email }),
  getEmailDomains: () => api.get('/auth/email-domains'),
}

export const userAPI = {
  getProfile: () => api.get('/user/profile'),
  changePassword: (data) => api.put('/user/password', data),
}

// ── Sprint 4 — ADMIN : utilisateurs, rôles, journal de sécurité ─────────────
export const adminAPI = {
  /** params = { q?, role?, state? (ACTIF|DESACTIVE|VERROUILLE), page?, size? } */
  getUsers:      (params)         => api.get('/admin/users', { params }),
  getUser:       (id)             => api.get(`/admin/users/${id}`),
  /** RM-AUTH-03 — data = { firstName, lastName, email, role? } ; un lien d'activation est envoyé */
  createUser:    (data)           => api.post('/admin/users', data),
  disableUser:   (id, reason)     => api.patch(`/admin/users/${id}/disable`, { reason }),
  enableUser:    (id, reason)     => api.patch(`/admin/users/${id}/enable`, { reason }),
  unlockUser:    (id)             => api.patch(`/admin/users/${id}/unlock`),
  sendResetLink: (id)             => api.post(`/admin/users/${id}/reset-password-link`),
  getRoles:      ()               => api.get('/admin/roles'),
  changeRole:    (id, role, reason) => api.patch(`/admin/users/${id}/role`, { role, reason }),

  /** params = { eventType?, email?, outcome?, from? (AAAA-MM-JJ), to?, page?, size? } */
  getAuditLogs:   (params) => api.get('/admin/audit-logs', { params }),
  getEventTypes:  ()       => api.get('/admin/audit-logs/event-types'),
  exportAuditLogs: (params) => api.get('/admin/audit-logs/export', { params, responseType: 'blob' }),

  // ── Sprint 5 — Paramètres, statistiques, tableau de bord ──
  getSettings:    ()               => api.get('/admin/settings'),
  /** values = { clé: valeur } ; une valeur vide remet la valeur par défaut */
  updateSettings: (values, reason) => api.put('/admin/settings', { values, reason }),
  /** params = { from?, to? } (AAAA-MM-JJ) */
  getStats:       (params)         => api.get('/admin/stats', { params }),
  getDashboard:   ()               => api.get('/admin/dashboard'),
}

export const personnelAPI = {
  /** Sprint 5 — RM-PERS-01 : vue du jour */
  getDashboard: () => api.get('/personnel/dashboard'),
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
  /** D1 — confirmCancellation=true annule les réservations futures de la salle. */
  remove:         (id, confirmCancellation = false) =>
    api.delete(`/rooms/${id}`, { params: { confirmCancellation } }),
  /** D1 — data = { newStatus, reason, confirmCancellation? } ; OCCUPEE est calculé, jamais envoyé. */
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
   * SC-125 — Modifier une demande EN_ATTENTE (créneau et motif, même salle).
   * @param {Object} data - { roomId, startTime, endTime, reason? }
   */
  update: (id, data) => api.put(`/bookings/${id}`, data),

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

  // ── D3 — Validation par le Personnel ──────────────────────
  getPending: (params) => api.get('/bookings/pending', { params }),
  approve:    (id)     => api.patch(`/bookings/${id}/approve`),
  reject:     (id, reason) => api.patch(`/bookings/${id}/reject`, { reason }),
  /** Sprint 5 — RM-PERS-02 : action = 'APPROVE' | 'REJECT', motif commun obligatoire pour un refus */
  bulkDecision: (ids, action, reason) => api.post('/bookings/bulk-decision', { ids, action, reason }),

  // ── D2 — Liste d'attente ──────────────────────────────────
  joinWaitlist:  (data)   => api.post('/bookings/waitlist', data),
  getMyWaitlist: (params) => api.get('/bookings/waitlist/my', { params }),
  leaveWaitlist: (id)     => api.patch(`/bookings/waitlist/${id}/cancel`),
}

// ── Sprint 4 — NOTIF : centre de notifications (cloche) ───────────────────────
export const notificationAPI = {
  /** params = { unreadOnly?, page?, size? } */
  getMine:     (params) => api.get('/notifications', { params }),
  unreadCount: ()       => api.get('/notifications/unread-count'),
  markRead:    (id)     => api.patch(`/notifications/${id}/read`),
  markAllRead: ()       => api.patch('/notifications/read-all'),
}

// ── Sprint 4 — SIGNAL : signalements de problèmes ─────────────────────────────
export const reportAPI = {
  /** data = { roomId, category, description, equipmentId? } — Étudiant, Professeur */
  create:       (data)     => api.post('/reports', data),
  getMine:      (params)   => api.get('/reports/my', { params }),
  /** params = { status?, roomId?, page?, size? } — Personnel */
  getAll:       (params)   => api.get('/reports', { params }),
  getById:      (id)       => api.get(`/reports/${id}`),
  changeStatus: (id, status, comment) => api.patch(`/reports/${id}/status`, { status, comment }),
  /** RM-REP-06 — confirmCancellation=true annule les réservations futures de la salle. */
  maintenance:  (id, confirmCancellation = false) =>
    api.post(`/reports/${id}/maintenance`, { confirmCancellation }),
  /** RM-REP-08 — L'équipement visé passe hors service ; la salle reste réservable. */
  markEquipmentOutOfOrder: (id) => api.post(`/reports/${id}/equipment-out-of-order`),
}

export default api
