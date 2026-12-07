import { useEffect, useMemo, useRef, useState } from 'react'
import { divIcon } from 'leaflet'
import { CircleMarker, MapContainer, Marker, Polygon, Popup, TileLayer, useMap } from 'react-leaflet'
import { api } from './api'
import FiltrosAnalisis from './FiltrosAnalisis'
import { CapaIdw, FiltrosIdw } from './InterpolacionIdw'
import { CapaKriging, FiltrosKriging } from './InterpolacionKriging'
import ExportarMapa from './ExportarMapa'

const iconos = {
  activa: divIcon({ className: 'marcador-estacion activa', iconSize: [20, 20], iconAnchor: [10, 10] }),
  inactiva: divIcon({ className: 'marcador-estacion inactiva', iconSize: [20, 20], iconAnchor: [10, 10] })
}

function AjustarVista({ estaciones }) {
  const mapa = useMap()
  useEffect(() => {
    const observer = new ResizeObserver(() => mapa.invalidateSize())
    observer.observe(mapa.getContainer())
    return () => observer.disconnect()
  }, [mapa])
  useEffect(() => {
    if (estaciones.length) {
      mapa.fitBounds(estaciones.map((e) => [e.latitud, e.longitud]), { padding: [35, 35], maxZoom: 13, animate: false })
    }
  }, [mapa, estaciones])
  return null
}

const valor = (dato, unidad) => dato == null ? '—' : `${dato} ${unidad}`

export default function Mapa() {
  const mapaRef = useRef(null)
  const [estaciones, setEstaciones] = useState([])
  const [filtro, setFiltro] = useState('todas')
  const [cargando, setCargando] = useState(true)
  const [error, setError] = useState('')
  const [intento, setIntento] = useState(0)
  const [mostrarEstaciones, setMostrarEstaciones] = useState(true)
  const [mostrarCalor, setMostrarCalor] = useState(false)
  const [resultado, setResultado] = useState(null)
  const [mostrarZonas, setMostrarZonas] = useState(false)
  const [zonas, setZonas] = useState([])
  const [errorZonas, setErrorZonas] = useState('')
  const [mostrarIdw, setMostrarIdw] = useState(false)
  const [idw, setIdw] = useState(null)
  const [mostrarKriging, setMostrarKriging] = useState(false)
  const [kriging, setKriging] = useState(null)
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

  useEffect(() => {
    if (!mostrarZonas) return
    const abort = new AbortController()
    setErrorZonas('')
    api('/api/zonas', { signal: abort.signal }).then(setZonas).catch((e) => {
      if (e.name !== 'AbortError') setErrorZonas('No se pudieron cargar las zonas.')
    })
    return () => abort.abort()
  }, [mostrarZonas])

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
        <label><input type="checkbox" checked={mostrarEstaciones} onChange={(e) => setMostrarEstaciones(e.target.checked)} /> Estaciones</label>
        <label><input type="checkbox" checked={mostrarCalor} onChange={(e) => { setMostrarCalor(e.target.checked); setResultado(null) }} /> Capa de calor (puntos)</label>
        <label><input type="checkbox" checked={mostrarZonas} onChange={(e) => setMostrarZonas(e.target.checked)} /> Zonas de estudio</label>
        <label><input type="checkbox" checked={mostrarIdw} onChange={(e) => { setMostrarIdw(e.target.checked); setIdw(null) }} /> Interpolación IDW</label>
        <label><input type="checkbox" checked={mostrarKriging} onChange={(e) => { setMostrarKriging(e.target.checked); setKriging(null) }} /> Interpolación Kriging</label>
        <ExportarMapa mapaRef={mapaRef} estado={{ mostrarEstaciones, visibles, mostrarCalor, resultado, mostrarZonas, zonas, mostrarIdw, idw, mostrarKriging, kriging }} />
        {errorZonas && <span className="falla" role="alert">{errorZonas}</span>}
        {cargando && <span role="status">Cargando estaciones…</span>}
        {error && <span className="falla" role="alert">{error} <button type="button" onClick={() => setIntento((n) => n + 1)}>Reintentar</button></span>}
        {!cargando && !error && visibles.length === 0 && <span role="status">
          {estaciones.length === 0 ? 'No hay estaciones registradas.' : 'No hay estaciones para el filtro seleccionado.'}
        </span>}
      </div>
      {mostrarCalor && <div className="mapa-controles">
        <span>Visualización basada en mediciones registradas; no representa interpolación espacial. Gris: sin clasificación. Los puntos en la misma estación pueden superponerse.</span>
        <FiltrosAnalisis onResultado={setResultado} />
        {resultado && <span>{resultado.cantidad === 0 ? 'Sin mediciones para estos filtros.' : `${resultado.cantidad} mediciones`}</span>}
      </div>}
      {mostrarIdw && <FiltrosIdw resultado={idw} onResultado={setIdw} />}
      {mostrarKriging && <FiltrosKriging resultado={kriging} onResultado={setKriging} />}
      <MapContainer ref={mapaRef} center={[19.43, -99.13]} zoom={6} zoomAnimation={false} className="mapa">
        <TileLayer attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>'
          url="https://tile.openstreetmap.org/{z}/{x}/{y}.png" />
        <AjustarVista estaciones={visibles} />
        {mostrarIdw && <CapaIdw resultado={idw} />}
        {mostrarKriging && <CapaKriging resultado={kriging} />}
        {mostrarZonas && zonas.map((z) => <Polygon key={z.id}
          positions={z.geometria.coordinates.map((ring) => ring.map(([lon, lat]) => [lat, lon]))}
          pathOptions={{ color: '#555', fillColor: '#999', fillOpacity: 0.15 }}>
          <Popup><strong>{z.nombre}</strong><br />{z.descripcion || 'Sin descripción'}<br />
            Estaciones asociadas: {z.cantidadEstaciones}</Popup>
        </Polygon>)}
        {mostrarCalor && resultado?.mediciones.map((m) => <CircleMarker key={m.id}
          center={[m.latitud, m.longitud]} radius={18}
          pathOptions={{ color: m.clasificacion?.colorHex ?? '#666666', fillColor: m.clasificacion?.colorHex ?? '#666666', fillOpacity: 0.65 }}>
          <Popup><strong>{m.estacion}</strong><br />{m.contaminante}: {m.valor} {m.unidad}<br />
            {m.clasificacion?.nivel ?? 'Sin clasificación'}<br />{new Date(m.fechaHora).toLocaleString()}</Popup>
        </CircleMarker>)}
        {mostrarEstaciones && visibles.map((e) => <Marker key={e.id} position={[e.latitud, e.longitud]}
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
              Clasificación configurada: {e.ultimaMedicion.clasificacion?.nivel ?? 'Sin clasificación'}<br />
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
