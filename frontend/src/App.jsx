import { lazy, Suspense, useEffect, useState } from 'react'
import Login from './Login'
import Estaciones from './Estaciones'
import Mediciones from './Mediciones'
import Meteorologia from './Meteorologia'
import Mapa from './Mapa'
import Analisis from './Analisis'
import Umbrales from './Umbrales'
import Zonas from './Zonas'
import Temporal from './Temporal'
import Correlacion from './Correlacion'
import Reportes from './Reportes'
import Importaciones from './Importaciones'
import { api, clearToken, getToken } from './api'

const Terreno3D = lazy(() => import('./Terreno3D'))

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
  const puedeImportar = usuario && ['ADMIN', 'TECNICO'].includes(usuario.rol)

  if (restaurando) return <p>Comprobando sesión…</p>
  if (sessionError) return <main className="login"><p role="alert">No se pudo comprobar la sesión. Recarga la página para reintentar.</p></main>
  if (!usuario) return <Login onLogin={setUsuario} />

  return (
    <div className="layout">
      <header className="barra">
        <h1>Monitoreo de calidad del aire</h1>
        <span>{usuario.nombre} · {usuario.rol}</span>
        <button type="button" onClick={() => { clearToken(); setUsuario(null); setSeccion('mapa') }}>Cerrar sesión</button>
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
        <button type="button" onClick={() => setSeccion('terreno')}>Terreno 3D</button>{' '}
        <button type="button" onClick={() => setSeccion('estaciones')}>Estaciones</button>{' '}
        <button type="button" onClick={() => setSeccion('mediciones')}>Mediciones</button>{' '}
        <button type="button" onClick={() => setSeccion('meteorologia')}>Meteorología</button>{' '}
        <button type="button" onClick={() => setSeccion('analisis')}>Análisis</button>{' '}
        <button type="button" onClick={() => setSeccion('umbrales')}>Umbrales</button>{' '}
        <button type="button" onClick={() => setSeccion('zonas')}>Zonas</button>{' '}
        <button type="button" onClick={() => setSeccion('temporal')}>Temporal</button>{' '}
        <button type="button" onClick={() => setSeccion('correlacion')}>Correlación</button>{' '}
        <button type="button" onClick={() => setSeccion('reportes')}>Reportes</button>{' '}
        {puedeImportar && <button type="button" onClick={() => setSeccion('importaciones')}>Importar datos</button>}
      </nav>
      {seccion === 'terreno' ? <Suspense fallback={<p role="status">Cargando visor 3D…</p>}><Terreno3D /></Suspense> : seccion === 'estaciones' ? <Estaciones rol={usuario.rol} /> : seccion === 'mediciones' ? <Mediciones rol={usuario.rol} /> : seccion === 'meteorologia' ? <Meteorologia rol={usuario.rol} /> : seccion === 'analisis' ? <Analisis /> : seccion === 'umbrales' ? <Umbrales rol={usuario.rol} /> : seccion === 'zonas' ? <Zonas rol={usuario.rol} /> : seccion === 'temporal' ? <Temporal /> : seccion === 'correlacion' ? <Correlacion /> : seccion === 'reportes' ? <Reportes /> : seccion === 'importaciones' && puedeImportar ? <Importaciones /> : <Mapa />}
    </div>
  )
}
