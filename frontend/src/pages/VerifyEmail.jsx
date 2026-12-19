import { useEffect, useRef, useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { authAPI } from '../services/api'

/**
 * Sprint 5 — D6 / RM-AUTH-16 — Confirmation de l'adresse d'un compte Administrateur
 * (lien reçu par email, valable 24 h, usage unique).
 */
export default function VerifyEmail() {
  const [params] = useSearchParams()
  const token = params.get('token') || ''
  const [state, setState] = useState(token ? 'loading' : 'error')
  const [message, setMessage] = useState(token ? '' : 'Le lien est incomplet.')
  const [email, setEmail] = useState('')
  const [resent, setResent] = useState(false)
  const done = useRef(false)

  useEffect(() => {
    if (!token || done.current) return
    done.current = true   // le lien est à usage unique : un seul appel, même en mode strict
    authAPI.verifyEmail(token)
      .then(r => { setState('ok'); setMessage(r.data.message) })
      .catch(err => { setState('error'); setMessage(err.response?.data?.message || 'Le lien de confirmation est invalide ou a expiré.') })
  }, [token])

  const resend = async (e) => {
    e.preventDefault()
    try { await authAPI.resendVerification(email) } catch { /* réponse identique dans tous les cas */ }
    setResent(true)
  }

  return (
    <div className="page-center">
      <div className="card">
        <div className="auth-logo">
          <div className="logo-icon">✉️</div>
          <h1>Confirmation de l'adresse</h1>
        </div>

        {state === 'loading' && <p style={{ textAlign: 'center', color: 'var(--gray-500)' }}>Vérification du lien…</p>}
        {state === 'ok' && (
          <>
            <div className="alert alert-success">✅ {message}</div>
            <Link to="/login"><button className="btn btn-primary">Se connecter</button></Link>
          </>
        )}
        {state === 'error' && (
          <>
            <div className="alert alert-error">⚠️ {message}</div>
            {resent ? (
              <div className="alert alert-success">Si ce compte attend une confirmation, un nouveau lien a été envoyé.</div>
            ) : (
              <form onSubmit={resend}>
                <div className="form-group">
                  <label>Recevoir un nouveau lien</label>
                  <input type="email" required value={email} onChange={e => setEmail(e.target.value)}
                         placeholder="vous@admin.univ.fr" />
                </div>
                <button type="submit" className="btn btn-primary">Renvoyer le lien</button>
              </form>
            )}
          </>
        )}
      </div>
    </div>
  )
}
