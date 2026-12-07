import { useEffect, useMemo, useState } from 'react'
import { divIcon } from 'leaflet'
import { MapContainer, Marker, Popup, TileLayer, useMap } from 'react-leaflet'
import { api } from './api'

const iconos = {
  activa: divIcon({ className: 'marcador-estacion activa', iconSize: [20, 20], iconAnchor: [10, 10] }),
  inactiva: divIcon({ className: 'marcador-estacion inactiva', iconSize: [20, 20], iconAnchor: [10, 10] })
}

function AjustarVista({ estaciones }) {
  const mapa = useMap()
  useEffect(() => {
    if (estaciones.length) {
      mapa.fitBounds(estaciones.map((e) => [e.latitud, e.longitud]), { padding: [35, 35], maxZoom: 13, animate: false })
    }
  }, [mapa, estaciones])
  return null
}

const valor = (dato, unidad) => dato == null ? '—' : `${dato} ${unidad}`

export default function Mapa() {
  const [estaciones, setEstaciones] = useState([])
  const [filtro, setFiltro] = useState('todas')
  const [cargando, setCargando] = useState(true)
  const [error, setError] = useState('')
  const [intento, setIntento] = useState(0)
  const visibles = useMemo(() => estaciones.filter((e) =>
    filtro === 'todas' || e.activa === (filtro === 'activas')), [estaciones, filtro])

  useEffect(() => {
    const abort = new AbortController()
    setCargando(true)
    setError('')
    api('/api/mapa/estaciones', { signal: abort.signal })
      .then(setEstaciones)
      .catch((e) => {
        if (e.name === 'AbortError') return
        setEstaciones([])
        setError(e.status === 401 ? 'La sesión ya no es válida. Vuelve a iniciar sesión.' : 'No se pudieron cargar las estaciones.')
      })
      .finally(() => { if (!abort.signal.aborted) setCargando(false) })
    return () => abort.abort()
  }, [intento])

  return (
    <main className="mapa-seccion">
      <div className="mapa-controles">
        <h2>Mapa</h2>
        <label>Estado de estaciones{' '}
          <select value={filtro} onChange={(e) => setFiltro(e.target.value)}>
            <option value="todas">Todas</option>
            <option value="activas">Activas</option>
            <option value="inactivas">Inactivas</option>
          </select>
        </label>
        <span>● Activa &nbsp; ■ Inactiva — colores por estado, no por riesgo</span>
        {cargando && <span role="status">Cargando estaciones…</span>}
        {error && <span className="falla" role="alert">{error} <button type="button" onClick={() => setIntento((n) => n + 1)}>Reintentar</button></span>}
        {!cargando && !error && visibles.length === 0 && <span role="status">
          {estaciones.length === 0 ? 'No hay estaciones registradas.' : 'No hay estaciones para el filtro seleccionado.'}
        </span>}
      </div>
      <MapContainer center={[19.43, -99.13]} zoom={6} zoomAnimation={false} className="mapa">
        <TileLayer attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>'
          url="https://tile.openstreetmap.org/{z}/{x}/{y}.png" />
        <AjustarVista estaciones={visibles} />
        {visibles.map((e) => <Marker key={e.id} position={[e.latitud, e.longitud]}
          icon={e.activa ? iconos.activa : iconos.inactiva} title={`${e.nombre} (${e.codigo})`} alt={`${e.nombre} (${e.codigo})`}>
          <Popup>
            <strong>{e.nombre}</strong><br />
            Código: {e.codigo}<br />
            Latitud: {e.latitud}<br />
            Longitud: {e.longitud}<br />
            Elevación: {valor(e.elevacion, 'm')}<br />
            Estado: {e.activa ? 'Activa' : 'Inactiva'}
            <h3>Última medición</h3>
            {e.ultimaMedicion ? <div>{e.ultimaMedicion.contaminante}: {e.ultimaMedicion.valor} {e.ultimaMedicion.unidad}<br />
              {new Date(e.ultimaMedicion.fechaHora).toLocaleString()}</div> : <div>Sin mediciones</div>}
            <h3>Última observación meteorológica</h3>
            {e.ultimaMeteorologia ? <div>
              Temperatura: {valor(e.ultimaMeteorologia.temperatura, '°C')}<br />
              Velocidad del viento: {valor(e.ultimaMeteorologia.velocidadViento, 'm/s')}<br />
              Dirección del viento: {valor(e.ultimaMeteorologia.direccionViento, '°')}<br />
              {new Date(e.ultimaMeteorologia.fechaHora).toLocaleString()}
            </div> : <div>Sin datos meteorológicos</div>}
          </Popup>
        </Marker>)}
      </MapContainer>
    </main>
  )
}
