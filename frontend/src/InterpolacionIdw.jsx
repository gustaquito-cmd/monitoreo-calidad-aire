import { useEffect, useMemo, useRef, useState } from 'react'
import { canvas } from 'leaflet'
import { Polygon, Popup, useMap } from 'react-leaflet'
import { api } from './api'

export function FiltrosIdw({ resultado, onResultado }) {
  const [zonas, setZonas] = useState([])
  const [contaminantes, setContaminantes] = useState([])
  const [filtro, setFiltro] = useState({ zonaId: '', contaminanteId: '', desde: '', hasta: '', potencia: '2', resolucion: '30' })
  const [error, setError] = useState('')
  const [cargando, setCargando] = useState(false)
  const solicitud = useRef(null)

  useEffect(() => {
    const abort = new AbortController()
    Promise.all([api('/api/zonas', { signal: abort.signal }), api('/api/contaminantes', { signal: abort.signal })])
      .then(([z, c]) => { setZonas(z); setContaminantes(c) })
      .catch((e) => { if (e.name !== 'AbortError') setError('No se pudieron cargar zonas y contaminantes.') })
    return () => { abort.abort(); solicitud.current?.abort() }
  }, [])

  function cambiar(campo, valor) {
    setFiltro((actual) => ({ ...actual, [campo]: valor }))
    onResultado(null)
  }

  async function consultar(event) {
    event.preventDefault()
    setError('')
    onResultado(null)
    if (new Date(filtro.desde) > new Date(filtro.hasta)) {
      setError('La fecha inicial debe ser anterior o igual a la fecha final.')
      return
    }
    setCargando(true)
    const abort = new AbortController()
    solicitud.current = abort
    try {
      const params = new URLSearchParams({ ...filtro, desde: new Date(filtro.desde).toISOString(), hasta: new Date(filtro.hasta).toISOString() })
      const resultado = await api(`/api/interpolacion/idw?${params}`, { signal: abort.signal })
      if (!abort.signal.aborted) onResultado(resultado)
    } catch (e) {
      if (!abort.signal.aborted) {
        setError(e.status === 422 ? 'No hay suficientes estaciones espacialmente distribuidas para realizar la interpolación.'
          : e.status === 400 ? 'Revisa fechas, potencia y resolución.'
            : e.status === 401 ? 'La sesión ya no es válida. Vuelve a iniciar sesión.'
              : 'No se pudo generar la interpolación.')
      }
    } finally { if (!abort.signal.aborted) setCargando(false) }
  }

  return <div className="idw-controles">
    <strong>Interpolación IDW — valores estimados</strong>
    <p>Los colores entre estaciones son estimaciones matemáticas y no mediciones directas. Promedio espacial estimado para el periodo seleccionado.</p>
    <p>La interpolación se limita al área cubierta por la envolvente de las estaciones disponibles.</p>
    <form className="filtros-analisis" onSubmit={consultar}>
      <label>Zona <select required disabled={cargando} value={filtro.zonaId} onChange={(e) => cambiar('zonaId', e.target.value)}>
        <option value="">Selecciona una zona</option>{zonas.map((z) => <option key={z.id} value={z.id}>{z.nombre}</option>)}
      </select></label>
      <label>Contaminante IDW <select required disabled={cargando} value={filtro.contaminanteId} onChange={(e) => cambiar('contaminanteId', e.target.value)}>
        <option value="">Selecciona un contaminante</option>{contaminantes.map((c) => <option key={c.id} value={c.id}>{c.codigo} ({c.unidad})</option>)}
      </select></label>
      <label>Desde IDW <input required type="datetime-local" disabled={cargando} value={filtro.desde} onChange={(e) => cambiar('desde', e.target.value)} /></label>
      <label>Hasta IDW <input required type="datetime-local" disabled={cargando} value={filtro.hasta} onChange={(e) => cambiar('hasta', e.target.value)} /></label>
      <label>Potencia <input required type="number" min="1" max="5" step="any" disabled={cargando} value={filtro.potencia} onChange={(e) => cambiar('potencia', e.target.value)} /></label>
      <label>Resolución <input required type="number" min="10" max="80" step="1" disabled={cargando} value={filtro.resolucion} onChange={(e) => cambiar('resolucion', e.target.value)} /></label>
      <button type="submit" disabled={cargando}>{cargando ? 'Calculando…' : 'Generar interpolación'}</button>
    </form>
    {error && <p className="falla" role="alert">{error}</p>}
    {resultado && <div>
      <p>Estaciones utilizadas: {resultado.metadata.estacionesUtilizadas}</p>
      <ul>{resultado.stations.map((e) => <li key={e.estacionId}>{e.nombre} ({e.codigo}): {e.valorRepresentativo} {resultado.metadata.unidad}</li>)}</ul>
      <strong>Leyenda: {resultado.metadata.contaminanteCodigo} ({resultado.metadata.unidad})</strong>
      {resultado.umbrales.length === 0 ? <p>Sin clasificación configurada</p> :
        <ul>{resultado.umbrales.map((u) => <li key={u.id}><span className="idw-color" style={{ backgroundColor: u.colorHex }} /> {u.nivel}: [{u.valorDesde}, {u.valorHasta ?? '∞'})</li>)}</ul>}
      {resultado.grid.some((p) => p.clasificacion === 'Sin clasificación') && <p><span className="idw-color" style={{ backgroundColor: '#666666' }} /> Sin clasificación</p>}
    </div>}
  </div>
}

export function CapaIdw({ resultado }) {
  const renderer = useMemo(() => canvas({ padding: 0.5 }), [])
  const mapa = useMap()
  const popupAbierto = useRef(null)
  useEffect(() => () => { if (mapa.hasLayer(renderer)) mapa.removeLayer(renderer) }, [mapa, renderer])
  useEffect(() => () => {
    if (popupAbierto.current && mapa.hasLayer(popupAbierto.current)) mapa.closePopup(popupAbierto.current)
  }, [mapa, resultado])
  if (!resultado) return null
  const { metadata } = resultado
  return resultado.grid.map((celda, i) => <Polygon key={i} positions={celda.geometria} renderer={renderer}
    pathOptions={{ stroke: false, fillColor: celda.colorHex, fillOpacity: 0.5 }}>
    <Popup eventHandlers={{ add: (e) => { popupAbierto.current = e.target } }}><strong>Valor estimado mediante IDW</strong><br />
      {metadata.contaminanteCodigo}: {celda.valorEstimado.toFixed(3)} {metadata.unidad}<br />
      {celda.clasificacion}<br />
      Periodo: {new Date(metadata.desde).toLocaleString()} — {new Date(metadata.hasta).toLocaleString()}
    </Popup>
  </Polygon>)
}
