import { useEffect, useRef, useState } from 'react'
import { api } from './api'
import { fechaUtc, numero } from './Temporal'

function Dispersion({ puntos, variable, unidad }) {
  const width = 720, height = 300, left = 75, right = 25, top = 25, bottom = 55
  const limites = puntos.reduce((a, p) => ({
    xmin: Math.min(a.xmin, p.variable), xmax: Math.max(a.xmax, p.variable),
    ymin: Math.min(a.ymin, p.concentracion), ymax: Math.max(a.ymax, p.concentracion)
  }), { xmin: Infinity, xmax: -Infinity, ymin: Infinity, ymax: -Infinity })
  const x = (v) => left + (v - limites.xmin) / (limites.xmax - limites.xmin) * (width - left - right)
  const y = (v) => height - bottom - (v - limites.ymin) / (limites.ymax - limites.ymin) * (height - top - bottom)
  return <div className="temporal-grafica"><svg viewBox={`0 0 ${width} ${height}`} role="img" aria-label="Gráfica de dispersión de correlación">
    <line x1={left} y1={top} x2={left} y2={height - bottom} stroke="#555" />
    <line x1={left} y1={height - bottom} x2={width - right} y2={height - bottom} stroke="#555" />
    <text x={left} y={15}>Concentración ({unidad})</text>
    <text x={left - 8} y={top + 4} textAnchor="end">{numero(limites.ymax)}</text>
    <text x={left - 8} y={height - bottom} textAnchor="end">{numero(limites.ymin)}</text>
    <text x={left} y={height - bottom + 16}>{numero(limites.xmin)}</text>
    <text x={width - right} y={height - bottom + 16} textAnchor="end">{numero(limites.xmax)}</text>
    <text x={width / 2} y={height - 8} textAnchor="middle">{variable}</text>
    {puntos.map((p) => <circle key={`${p.estacionId}-${p.horaUtc}`} cx={x(p.variable)} cy={y(p.concentracion)} r="4" fill="#245c9e" tabIndex="0">
      <title>{`${p.estacion} · ${fechaUtc(p.horaUtc)} · ${numero(p.variable)} · ${numero(p.concentracion)} ${unidad}${p.direccionViento == null ? '' : ` · Dirección viento ${numero(p.direccionViento)}°`}`}</title>
    </circle>)}
  </svg></div>
}

export default function Correlacion() {
  const [contaminantes, setContaminantes] = useState([])
  const [estaciones, setEstaciones] = useState([])
  const [form, setForm] = useState({ contaminanteId: '', estacionId: '', variable: 'TEMPERATURA', desde: '', hasta: '' })
  const [resultado, setResultado] = useState(null)
  const [error, setError] = useState('')
  const [cargando, setCargando] = useState(false)
  const solicitud = useRef(null)

  useEffect(() => {
    const abort = new AbortController()
    Promise.all([api('/api/contaminantes', { signal: abort.signal }), api('/api/estaciones', { signal: abort.signal })])
      .then(([c, e]) => { setContaminantes(c); setEstaciones(e) })
      .catch((e) => { if (e.name !== 'AbortError') setError('No se pudieron cargar los filtros.') })
    return () => { abort.abort(); solicitud.current?.abort() }
  }, [])

  function cambiar(campo, valor) {
    setForm((f) => ({ ...f, [campo]: valor }))
    setResultado(null)
    setError('')
  }
  async function consultar(event) {
    event.preventDefault()
    setError('')
    setResultado(null)
    if (new Date(form.desde) >= new Date(form.hasta)) {
      setError('La fecha inicial debe ser anterior a la fecha final.')
      return
    }
    const params = new URLSearchParams({ contaminanteId: form.contaminanteId, variable: form.variable,
      desde: new Date(form.desde).toISOString(), hasta: new Date(form.hasta).toISOString() })
    if (form.estacionId) params.set('estacionId', form.estacionId)
    const abort = new AbortController()
    solicitud.current = abort
    setCargando(true)
    try {
      const datos = await api(`/api/analisis/correlacion?${params}`, { signal: abort.signal })
      if (!abort.signal.aborted) setResultado(datos)
    } catch (e) {
      if (!abort.signal.aborted) setError(e.status === 422 ? e.message
        : e.status === 400 ? 'Revisa los filtros y las fechas.'
          : e.status === 404 ? 'La estación o el contaminante no existe.'
            : e.status === 401 ? 'La sesión ya no es válida. Vuelve a iniciar sesión.'
              : 'No se pudo consultar la correlación.')
    } finally { if (!abort.signal.aborted) setCargando(false) }
  }
  const etiqueta = form.variable === 'TEMPERATURA' ? 'Temperatura (°C)' : 'Velocidad del viento (m/s)'
  return <main className="estaciones">
    <h2>Correlación</h2>
    <p>Correlación no implica causalidad. Se comparan promedios por estación y hora UTC; las fechas se introducen en hora local.</p>
    <form className="filtros-analisis" onSubmit={consultar}>
      <label>Contaminante <select required disabled={cargando} value={form.contaminanteId} onChange={(e) => cambiar('contaminanteId', e.target.value)}>
        <option value="">Selecciona un contaminante</option>
        {contaminantes.map((c) => <option key={c.id} value={c.id}>{c.codigo} ({c.unidad})</option>)}
      </select></label>
      <label>Variable meteorológica <select disabled={cargando} value={form.variable} onChange={(e) => cambiar('variable', e.target.value)}>
        <option value="TEMPERATURA">Temperatura</option><option value="VELOCIDAD_VIENTO">Velocidad del viento</option>
      </select></label>
      <label>Estación <select disabled={cargando} value={form.estacionId} onChange={(e) => cambiar('estacionId', e.target.value)}>
        <option value="">Todas las estaciones</option>
        {estaciones.map((e) => <option key={e.id} value={e.id}>{e.nombre} ({e.codigo})</option>)}
      </select></label>
      <label>Desde <input required type="datetime-local" disabled={cargando} value={form.desde} onChange={(e) => cambiar('desde', e.target.value)} /></label>
      <label>Hasta <input required type="datetime-local" disabled={cargando} value={form.hasta} onChange={(e) => cambiar('hasta', e.target.value)} /></label>
      <button type="submit" disabled={cargando}>{cargando ? 'Consultando…' : 'Analizar'}</button>
    </form>
    {error && <p className="falla" role="alert">{error}</p>}
    {resultado && <>
      <p>Coeficiente r: {numero(resultado.coeficientePearson)} · Dirección: {resultado.direccion} · Intensidad: {resultado.intensidad} · Pares: {resultado.pares}</p>
      <p>Media variable: {numero(resultado.mediaVariable)} · Desviación estándar: {numero(resultado.desviacionVariable)} ·
        Media contaminante: {numero(resultado.mediaContaminante)} · Desviación estándar: {numero(resultado.desviacionContaminante)}</p>
      <Dispersion puntos={resultado.puntos} variable={etiqueta} unidad={resultado.contaminante.unidad} />
      <p>La dirección del viento es contexto, calculada como media circular cuando está disponible; no se correlaciona.</p>
      <div className="tabla-contenedor"><table><thead><tr><th>Estación</th><th>Hora UTC</th><th>{etiqueta}</th><th>Concentración ({resultado.contaminante.unidad})</th><th>Dirección del viento</th></tr></thead>
        <tbody>{resultado.puntos.map((p) => <tr key={`${p.estacionId}-${p.horaUtc}`}><td>{p.estacion}</td><td>{fechaUtc(p.horaUtc)}</td>
          <td>{numero(p.variable)}</td><td>{numero(p.concentracion)}</td><td>{p.direccionViento == null ? '—' : `${numero(p.direccionViento)}°`}</td></tr>)}</tbody>
      </table></div>
    </>}
  </main>
}
