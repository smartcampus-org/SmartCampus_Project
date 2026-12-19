import { useState, useEffect, useRef, useCallback } from 'react'
import { useNavigate, Link } from 'react-router-dom'
import { notificationAPI } from '../services/api'
import { timeAgo } from '../utils/labels'

/**
 * Sprint 4 — NOTIF — Cloche de la barre de navigation.
 * Badge = nombre de non lues (rafraîchi toutes les 30 s), menu des 8 dernières notifications,
 * « marquer comme lu » au clic et « Tout marquer comme lu ».
 */
const POLL_MS = 30_000

export default function NotificationBell() {
  const navigate = useNavigate()
  const [count,   setCount]   = useState(0)
  const [open,    setOpen]    = useState(false)
  const [items,   setItems]   = useState([])
  const [loading, setLoading] = useState(false)
  const ref = useRef(null)

  const refreshCount = useCallback(async () => {
    try {
      const r = await notificationAPI.unreadCount()
      setCount(r.data.count)
    } catch { /* silencieux : la cloche n'est pas critique */ }
  }, [])

  const loadItems = useCallback(async () => {
    setLoading(true)
    try {
      const r = await notificationAPI.getMine({ size: 8 })
      setItems(r.data.content)
    } catch { /* ignore */ } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    refreshCount()
    const t = setInterval(refreshCount, POLL_MS)
    return () => clearInterval(t)
  }, [refreshCount])

  // Fermer au clic à l'extérieur
  useEffect(() => {
    if (!open) return
    const onClick = e => { if (ref.current && !ref.current.contains(e.target)) setOpen(false) }
    document.addEventListener('mousedown', onClick)
    return () => document.removeEventListener('mousedown', onClick)
  }, [open])

  const toggle = () => {
    if (!open) loadItems()
    setOpen(!open)
  }

  const openItem = async (n) => {
    if (!n.read) {
      try { await notificationAPI.markRead(n.id) } catch { /* ignore */ }
      setItems(list => list.map(x => x.id === n.id ? { ...x, read: true } : x))
      setCount(c => Math.max(0, c - 1))
    }
    if (n.link) {
      setOpen(false)
      navigate(n.link)
    }
  }

  const markAll = async () => {
    try {
      await notificationAPI.markAllRead()
      setItems(list => list.map(x => ({ ...x, read: true })))
      setCount(0)
    } catch { /* ignore */ }
  }

  return (
    <div ref={ref} style={{ position: 'relative' }}>
      <button
        onClick={toggle}
        aria-label={`Notifications${count ? ` (${count} non lues)` : ''}`}
        title="Notifications"
        style={{
          position: 'relative', background: open ? 'var(--primary-light)' : 'transparent',
          border: 'none', borderRadius: 10, padding: '6px 10px', cursor: 'pointer', fontSize: 20,
        }}
      >
        🔔
        {count > 0 && (
          <span style={{
            position: 'absolute', top: 0, right: 0, minWidth: 18, height: 18, padding: '0 5px',
            borderRadius: 9, background: '#DC2626', color: 'white', fontSize: 11, fontWeight: 700,
            display: 'flex', alignItems: 'center', justifyContent: 'center',
          }}>
            {count > 99 ? '99+' : count}
          </span>
        )}
      </button>

      {open && (
        <div style={{
          position: 'absolute', right: 0, top: 'calc(100% + 8px)', width: 360, maxHeight: 460,
          overflowY: 'auto', background: 'var(--glass-strong)', backdropFilter: 'var(--blur)', borderRadius: 12, zIndex: 900,
          boxShadow: '0 12px 32px rgba(0,0,0,0.15)', border: '1px solid var(--glass-border)',
        }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', padding: '12px 16px', borderBottom: '1px solid var(--gray-200)' }}>
            <strong style={{ fontSize: 15 }}>Notifications</strong>
            {count > 0 && (
              <button onClick={markAll} style={{ background: 'none', border: 'none', color: 'var(--primary)', cursor: 'pointer', fontSize: 13, fontWeight: 600 }}>
                Tout marquer comme lu
              </button>
            )}
          </div>

          {loading && <div style={{ padding: 20, textAlign: 'center', color: 'var(--gray-400)', fontSize: 14 }}>Chargement…</div>}
          {!loading && items.length === 0 && (
            <div style={{ padding: 28, textAlign: 'center', color: 'var(--gray-400)', fontSize: 14 }}>Aucune notification</div>
          )}
          {!loading && items.map(n => (
            <div key={n.id} onClick={() => openItem(n)}
                 style={{
                   padding: '12px 16px', borderBottom: '1px solid var(--gray-100)', cursor: 'pointer',
                   background: n.read ? 'rgba(255,255,255,.07)' : 'rgba(56,189,248,.16)', display: 'flex', gap: 10,
                 }}>
              <span style={{ width: 8, height: 8, borderRadius: 4, marginTop: 6, flexShrink: 0, background: n.read ? 'transparent' : 'var(--primary)' }} />
              <div style={{ minWidth: 0 }}>
                <div style={{ fontWeight: n.read ? 500 : 700, fontSize: 14, color: 'var(--gray-800)' }}>{n.title}</div>
                <div style={{ fontSize: 13, color: 'var(--gray-600)', marginTop: 2, whiteSpace: 'pre-line',
                              overflow: 'hidden', display: '-webkit-box', WebkitLineClamp: 3, WebkitBoxOrient: 'vertical' }}>
                  {n.message}
                </div>
                <div style={{ fontSize: 11, color: 'var(--gray-400)', marginTop: 4 }}>{timeAgo(n.createdAt)}</div>
              </div>
            </div>
          ))}

          <Link to="/notifications" onClick={() => setOpen(false)}
                style={{ display: 'block', textAlign: 'center', padding: 12, fontSize: 13, fontWeight: 600, color: 'var(--primary)', textDecoration: 'none' }}>
            Voir toutes les notifications
          </Link>
        </div>
      )}
    </div>
  )
}
