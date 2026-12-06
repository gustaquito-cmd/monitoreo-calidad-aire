import { useState } from 'react'
import { api, setToken, clearToken } from './api'

export default function Login({ onLogin }) {
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [visible, setVisible] = useState(false)
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(false)

  async function submit(event) {
    event.preventDefault()
    setError('')
    setLoading(true)
    try {
      const result = await api('/api/auth/login', {
        method: 'POST',
        body: JSON.stringify({ email, password }),
      })
      setToken(result.token)
      const usuario = await api('/api/auth/me')
      setPassword('')
      onLogin(usuario)
    } catch (e) {
      clearToken()
      setError(e.status === 401 ? 'Credenciales inválidas' : 'No se pudo iniciar sesión. Inténtalo de nuevo.')
    } finally {
      setLoading(false)
    }
  }

  return (
    <main className="login">
      <form className="login-form" onSubmit={submit}>
        <h1>Iniciar sesión</h1>
        <label htmlFor="email">Correo electrónico</label>
        <input id="email" type="email" autoComplete="username" required value={email}
          onChange={(e) => setEmail(e.target.value)} />
        <label htmlFor="password">Contraseña</label>
        <input id="password" type={visible ? 'text' : 'password'} autoComplete="current-password"
          required value={password} onChange={(e) => setPassword(e.target.value)} />
        <button type="button" onClick={() => setVisible(!visible)}>
          {visible ? 'Ocultar contraseña' : 'Mostrar contraseña'}
        </button>
        {error && <p role="alert" className="falla">{error}</p>}
        <button type="submit" disabled={loading}>{loading ? 'Iniciando…' : 'Entrar'}</button>
      </form>
    </main>
  )
}
