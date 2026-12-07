import { useEffect, useMemo, useRef, useState } from 'react'
import { canvas } from 'leaflet'
import { Polygon, Popup, useMap } from 'react-leaflet'
import { api } from './api'

export function FiltrosKriging({ resultado, onResultado }) {
  const [zonas, setZonas] = useState([])
  const [contaminantes, setContaminantes] = useState([])
  const [filtro, setFiltro] = useState({ zonaId: '', contaminanteId: '', desde: '', hasta: '', resolucion: '30', modeloVariograma: 'ESFERICO' })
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
    solicitud.current?.abort()
    solicitud.current = null
    setCargando(false)
    setError('')
    setFiltro((actual) => ({ ...actual, [campo]: valor }))
    onResultado(null)
  }

  async function consultar(event) {
    event.preventDefault()
    solicitud.current?.abort()
    setError('')
    onResultado(null)
    if (new Date(filtro.desde) > new Date(filtro.hasta)) {
      setCargando(false)
      setError('La fecha inicial debe ser anterior o igual a la fecha final.')
      return
    }
    const abort = new AbortController()
    solicitud.current = abort
    setCargando(true)
    try {
      const params = new URLSearchParams({ ...filtro, desde: new Date(filtro.desde).toISOString(), hasta: new Date(filtro.hasta).toISOString() })
      const datos = await api(`/api/interpolacion/kriging?${params}`, { signal: abort.signal })
      if (!abort.signal.aborted) onResultado(datos)
    } catch (e) {
      if (!abort.signal.aborted) setError(e.status === 422 ? 'No se pudo calcular Kriging: datos insuficientes o variograma inestable.'
        : e.status === 400 ? 'Revisa fechas, modelo y resolución.'
          : e.status === 401 ? 'La sesión ya no es válida. Vuelve a iniciar sesión.'
            : 'No se pudo generar la estimación Kriging.')
    } finally { if (!abort.signal.aborted) setCargando(false) }
  }

  return <div className="idw-controles">
    <strong>Estimación Kriging — no son mediciones reales</strong>
    <p>Estimación para el periodo seleccionado, limitada a la zona y a la envolvente de las estaciones.</p>
    <form className="filtros-analisis" onSubmit={consultar}>
      <label>Zona Kriging <select required value={filtro.zonaId} onChange={(e) => cambiar('zonaId', e.target.value)}>
        <option value="">Selecciona una zona</option>{zonas.map((z) => <option key={z.id} value={z.id}>{z.nombre}</option>)}
      </select></label>
      <label>Contaminante Kriging <select required value={filtro.contaminanteId} onChange={(e) => cambiar('contaminanteId', e.target.value)}>
        <option value="">Selecciona un contaminante</option>{contaminantes.map((c) => <option key={c.id} value={c.id}>{c.codigo} ({c.unidad})</option>)}
      </select></label>
      <label>Desde Kriging <input required type="datetime-local" value={filtro.desde} onChange={(e) => cambiar('desde', e.target.value)} /></label>
      <label>Hasta Kriging <input required type="datetime-local" value={filtro.hasta} onChange={(e) => cambiar('hasta', e.target.value)} /></label>
      <label>Resolución Kriging <input required type="number" min="10" max="80" step="1" value={filtro.resolucion} onChange={(e) => cambiar('resolucion', e.target.value)} /></label>
      <label>Modelo variograma <select value={filtro.modeloVariograma} onChange={(e) => cambiar('modeloVariograma', e.target.value)}>
        <option value="ESFERICO">Esférico</option><option value="EXPONENCIAL">Exponencial</option><option value="GAUSSIANO">Gaussiano</option>
      </select></label>
      <button type="submit" disabled={cargando}>{cargando ? 'Calculando…' : 'Generar estimación Kriging'}</button>
    </form>
    {error && <p className="falla" role="alert">{error}</p>}
    {resultado && <div>
      <p>Estaciones utilizadas: {resultado.metadata.estacionesUtilizadas}</p>
      <strong>Leyenda Kriging: {resultado.metadata.contaminanteCodigo} ({resultado.metadata.unidad})</strong>
      {resultado.umbrales.length === 0 ? <p>Sin clasificación configurada</p> :
        <ul>{resultado.umbrales.map((u) => <li key={u.id}><span className="idw-color" style={{ backgroundColor: u.colorHex }} /> {u.nivel}: [{u.valorDesde}, {u.valorHasta ?? '∞'})</li>)}</ul>}
      {resultado.grid.some((p) => p.clasificacion === 'Sin clasificación') && <p><span className="idw-color" style={{ backgroundColor: '#666666' }} /> Sin clasificación</p>}
    </div>}
  </div>
}

export function CapaKriging({ resultado }) {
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
    <Popup eventHandlers={{ add: (e) => { popupAbierto.current = e.target } }}><strong>Estimación Kriging</strong><br />
      {metadata.contaminanteCodigo}: {celda.valorEstimado.toFixed(3)} {metadata.unidad}<br />
      {celda.clasificacion}<br />
      Modelo: {metadata.modeloVariograma}<br />
      Varianza: {celda.varianzaKriging.toFixed(3)}
    </Popup>
  </Polygon>)
}
