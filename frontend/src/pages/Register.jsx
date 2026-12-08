import { useState } from 'react'
import { useNavigate, Link } from 'react-router-dom'
import { authAPI } from '../services/api'

/**
 * RM-AUTH-01 — Le rôle est attribué automatiquement par le backend
 * selon le domaine de l'email. Le champ "rôle" a été retiré du formulaire.
 *
 * Domaines acceptés :
 *   @etu.univ.fr          → ETUDIANT
 *   prof.xxx@univ.fr      → PROFESSEUR
 *   personnel.xxx@univ.fr → PERSONNEL
 *   @admin.univ.fr        → ADMIN
 *   @smartcampus.ma       → selon préfixe (legacy)
 */
export default function Register() {
  const navigate = useNavigate()
  const [form, setForm] = useState({
    firstName: '', lastName: '', email: '', password: ''
  })
  const [errors,  setErrors]  = useState({})
  const [success, setSuccess] = useState('')
  const [loading, setLoading] = useState(false)

  const handleChange = e => {
    setForm({ ...form, [e.target.name]: e.target.value })
    setErrors({ ...errors, [e.target.name]: '', general: '' })
  }

  const handleSubmit = async e => {
    e.preventDefault()
    setLoading(true)
    setErrors({})
    try {
      await authAPI.register(form)
      setSuccess('Compte créé avec succès ! Redirection vers la connexion...')
      setTimeout(() => navigate('/login'), 2500)
    } catch (err) {
      const data = err.response?.data
      if (typeof data === 'object' && !data.message) {
        setErrors(data)
      } else {
        setErrors({ general: data?.message || 'Erreur lors de l\'inscription' })
      }
    } finally {
      setLoading(false)
    }
  }

  return (
    <div className="page-center">
      <div className="card" style={{ maxWidth: 500 }}>
        <div className="auth-logo">
          <div className="logo-icon">🎓</div>
          <h1>Créer un compte</h1>
          <p>Utilisez votre e-mail institutionnel</p>
        </div>

        {errors.general && (
          <div className="alert alert-error">⚠️ {errors.general}</div>
        )}
        {success && (
          <div className="alert alert-success">✅ {success}</div>
        )}

        <form onSubmit={handleSubmit}>
          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 16 }}>
            <div className="form-group" style={{ marginBottom: 0 }}>
              <label>Prénom</label>
              <input
                name="firstName"
                placeholder="Alice"
                value={form.firstName}
                onChange={handleChange}
                required
                className={errors.firstName ? 'error' : ''}
              />
              {errors.firstName && <span className="error-text">{errors.firstName}</span>}
            </div>
            <div className="form-group" style={{ marginBottom: 0 }}>
              <label>Nom</label>
              <input
                name="lastName"
                placeholder="Dupont"
                value={form.lastName}
                onChange={handleChange}
                required
                className={errors.lastName ? 'error' : ''}
              />
              {errors.lastName && <span className="error-text">{errors.lastName}</span>}
            </div>
          </div>

          <div className="form-group" style={{ marginTop: 16 }}>
            <label>E-mail institutionnel</label>
            <input
              type="email"
              name="email"
              placeholder="alice@etu.univ.fr ou prof.dupont@univ.fr"
              value={form.email}
              onChange={handleChange}
              required
              className={errors.email ? 'error' : ''}
            />
            {errors.email && <span className="error-text">{errors.email}</span>}
            <span style={{ fontSize: 12, color: 'var(--gray-400)', marginTop: 4, display: 'block' }}>
              Le rôle est attribué automatiquement selon votre domaine email.
            </span>
          </div>

          <div className="form-group">
            <label>Mot de passe</label>
            <input
              type="password"
              name="password"
              placeholder="Min. 8 car. — 1 maj., 1 min., 1 chiffre, 1 symbole"
              value={form.password}
              onChange={handleChange}
              required
              className={errors.password ? 'error' : ''}
            />
            {errors.password && <span className="error-text">{errors.password}</span>}
          </div>

          <button type="submit" className="btn btn-primary" disabled={loading}>
            {loading && <span className="spinner" />}
            {loading ? 'Création...' : 'Créer mon compte'}
          </button>
        </form>

        <div className="auth-footer">
          Déjà un compte ? <Link to="/login">Se connecter</Link>
        </div>

        {/* Info domaines */}
        <div style={{
          marginTop: 20,
          padding: '12px 16px',
          background: 'var(--gray-100)',
          borderRadius: 8,
          fontSize: 12,
          color: 'var(--gray-600)',
          lineHeight: 1.6,
        }}>
          <strong>Domaines acceptés :</strong><br />
          <code>@etu.univ.fr</code> → Étudiant<br />
          <code>prof.xxx@univ.fr</code> → Professeur<br />
          <code>personnel.xxx@univ.fr</code> → Personnel<br />
          <code>@admin.univ.fr</code> → Administrateur
        </div>
      </div>
    </div>
  )
}
