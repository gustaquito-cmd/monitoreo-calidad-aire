import { useEffect, useState } from 'react'
import { MapContainer, TileLayer } from 'react-leaflet'
import Login from './Login'
import Estaciones from './Estaciones'
import Mediciones from './Mediciones'
import Meteorologia from './Meteorologia'
import { api, clearToken, getToken } from './api'

export default function App() {
  const [usuario, setUsuario] = useState(null)
  const [restaurando, setRestaurando] = useState(Boolean(getToken()))
  const [sessionError, setSessionError] = useState(false)
  const [estado, setEstado] = useState(null)
  const [error, setError] = useState(false)
  const [seccion, setSeccion] = useState('mapa')

  useEffect(() => {
    if (!getToken()) return
    api('/api/auth/me')
      .then(setUsuario)
      .catch((e) => {
        if (e.status === 401) clearToken()
        else setSessionError(true)
      })
      .finally(() => setRestaurando(false))
  }, [])

  useEffect(() => {
    if (!usuario) return
    fetch('/api/health')
      .then((r) => r.json())
      .then(setEstado)
      .catch(() => setError(true))
  }, [usuario])

  const conectado = estado?.status === 'UP' && estado?.database === 'UP'

  if (restaurando) return <p>Comprobando sesión…</p>
  if (sessionError) return <main className="login"><p role="alert">No se pudo comprobar la sesión. Recarga la página para reintentar.</p></main>
  if (!usuario) return <Login onLogin={setUsuario} />

  return (
    <div className="layout">
      <header className="barra">
        <h1>Monitoreo de calidad del aire</h1>
        <span>{usuario.nombre} · {usuario.rol}</span>
        <button type="button" onClick={() => { clearToken(); setUsuario(null) }}>Cerrar sesión</button>
        <p className={`estado ${conectado ? 'ok' : 'falla'}`}>
          {error
            ? 'Sin conexión con el servidor'
            : !estado
              ? 'Conectando…'
              : conectado
                ? `Servidor y base de datos activos · PostGIS ${estado.postgis}`
                : 'El servidor responde, pero la base de datos no'}
        </p>
      </header>
      <nav className="secciones">
        <button type="button" onClick={() => setSeccion('mapa')}>Mapa</button>{' '}
        <button type="button" onClick={() => setSeccion('estaciones')}>Estaciones</button>{' '}
        <button type="button" onClick={() => setSeccion('mediciones')}>Mediciones</button>{' '}
        <button type="button" onClick={() => setSeccion('meteorologia')}>Meteorología</button>
      </nav>
      {seccion === 'estaciones' ? <Estaciones rol={usuario.rol} /> : seccion === 'mediciones' ? <Mediciones rol={usuario.rol} /> : seccion === 'meteorologia' ? <Meteorologia rol={usuario.rol} /> : <MapContainer center={[19.43, -99.13]} zoom={6} className="mapa">
        <TileLayer
          attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>'
          url="https://tile.openstreetmap.org/{z}/{x}/{y}.png"
        />
      </MapContainer>}
    </div>
  )
}
