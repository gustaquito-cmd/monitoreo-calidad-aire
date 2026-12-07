import { useEffect, useRef, useState } from 'react'
import { api } from './api'

export const numero = (n) => n == null ? '—' : new Intl.NumberFormat('es', { maximumFractionDigits: 3 }).format(n)
export const fechaUtc = (valor) => new Date(valor).toLocaleString('es', {
  timeZone: 'UTC', year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit'
}) + ' UTC'

export function Grafica({ serie, unidad }) {
  const width = 720, height = 260, izquierda = 65, derecha = 20, arriba = 20, abajo = 45
  const tiempos = serie.map((p) => new Date(p.inicioPeriodo).getTime())
  const valores = serie.map((p) => p.promedio)
  const tMin = tiempos[0], tMax = tiempos[tiempos.length - 1]
  const vMin = valores.reduce((a, b) => Math.min(a, b)), vMax = valores.reduce((a, b) => Math.max(a, b))
  const x = (t) => tMin === tMax ? (izquierda + width - derecha) / 2
    : izquierda + (t - tMin) / (tMax - tMin) * (width - izquierda - derecha)
  const y = (v) => vMin === vMax ? (arriba + height - abajo) / 2
    : height - abajo - (v - vMin) / (vMax - vMin) * (height - arriba - abajo)
  const path = serie.map((p, i) => `${i ? 'L' : 'M'} ${x(tiempos[i])} ${y(p.promedio)}`).join(' ')
  return <div className="temporal-grafica">
    <svg viewBox={`0 0 ${width} ${height}`} role="img" aria-label={`Promedio de concentración por periodo, unidad ${unidad}`}>
      <line x1={izquierda} y1={arriba} x2={izquierda} y2={height - abajo} stroke="#555" />
      <line x1={izquierda} y1={height - abajo} x2={width - derecha} y2={height - abajo} stroke="#555" />
      <text x={izquierda} y={12}>Concentración ({unidad})</text>
      <text x={izquierda - 8} y={arriba + 4} textAnchor="end">{numero(vMax)}</text>
      <text x={izquierda - 8} y={height - abajo} textAnchor="end">{numero(vMin)}</text>
      <text x={izquierda} y={height - 15}>{fechaUtc(serie[0].inicioPeriodo)}</text>
      {serie.length > 1 && <text x={width - derecha} y={height - 15} textAnchor="end">{fechaUtc(serie[serie.length - 1].inicioPeriodo)}</text>}
      <path d={path} fill="none" stroke="#245c9e" strokeWidth="2" />
      {serie.map((p, i) => <circle key={p.inicioPeriodo} cx={x(tiempos[i])} cy={y(p.promedio)} r="5" fill="#245c9e" tabIndex="0">
        <title>{`${fechaUtc(p.inicioPeriodo)} · Promedio ${numero(p.promedio)} ${unidad} · Mínimo ${numero(p.minimo)} · Máximo ${numero(p.maximo)} · Cantidad ${p.cantidadMediciones}`}</title>
      </circle>)}
    </svg>
  </div>
}

function Resumen({ titulo, stats, unidad }) {
  return <section><h3>{titulo}</h3>
    {stats.cantidad === 0 ? <p>Sin mediciones en este periodo.</p> :
      <p>Cantidad: {stats.cantidad} · Mínimo: {numero(stats.minimo)} · Máximo: {numero(stats.maximo)} ·
        Promedio: {numero(stats.promedio)} {unidad} · {stats.clasificacion}</p>}
  </section>
}

export default function Temporal() {
  const [modo, setModo] = useState('serie')
  const [contaminantes, setContaminantes] = useState([])
  const [estaciones, setEstaciones] = useState([])
  const [form, setForm] = useState({ contaminanteId: '', estacionId: '', desde: '', hasta: '', agrupacion: 'DIA',
    periodoADesde: '', periodoAHasta: '', periodoBDesde: '', periodoBHasta: '' })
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
  }

  function cambiarModo(nuevo) {
    solicitud.current?.abort()
    setCargando(false)
    setModo(nuevo)
    setError('')
    setResultado(null)
  }

  async function consultar(event) {
    event.preventDefault()
    setError('')
    setResultado(null)
    const campos = modo === 'serie' ? ['desde', 'hasta'] : ['periodoADesde', 'periodoAHasta', 'periodoBDesde', 'periodoBHasta']
    if (new Date(form[campos[0]]) > new Date(form[campos[1]]) ||
        (modo === 'comparacion' && new Date(form.periodoBDesde) > new Date(form.periodoBHasta))) {
      setError('La fecha inicial debe ser anterior o igual a la fecha final en cada periodo.')
      return
    }
    const params = new URLSearchParams({ contaminanteId: form.contaminanteId })
    if (form.estacionId) params.set('estacionId', form.estacionId)
    campos.forEach((campo) => params.set(campo, new Date(form[campo]).toISOString()))
    if (modo === 'serie') params.set('agrupacion', form.agrupacion)
    const abort = new AbortController()
    solicitud.current = abort
    setCargando(true)
    try {
      const datos = await api(`/api/analisis/${modo === 'serie' ? 'temporal' : 'comparacion'}?${params}`, { signal: abort.signal })
      if (!abort.signal.aborted) setResultado(datos)
    } catch (e) {
      if (!abort.signal.aborted) setError(e.status === 400 ? 'Revisa los filtros y las fechas.'
        : e.status === 404 ? 'La estación o el contaminante no existe.'
          : e.status === 401 ? 'La sesión ya no es válida. Vuelve a iniciar sesión.'
            : 'No se pudo consultar el análisis temporal.')
    } finally { if (!abort.signal.aborted) setCargando(false) }
  }

  const campoFecha = (campo, etiqueta) => <label>{etiqueta} <input required type="datetime-local" disabled={cargando}
    value={form[campo]} onChange={(e) => cambiar(campo, e.target.value)} /></label>

  return <main className="estaciones">
    <h2>Temporal</h2>
    <p>Las fechas de entrada se interpretan en hora local. Los periodos de la serie se agrupan en UTC; la semana comienza el lunes.</p>
    <p><button type="button" aria-pressed={modo === 'serie'} onClick={() => cambiarModo('serie')}>Evolución temporal</button>{' '}
      <button type="button" aria-pressed={modo === 'comparacion'} onClick={() => cambiarModo('comparacion')}>Comparar periodos</button></p>
    <form className="filtros-analisis" onSubmit={consultar}>
      <label>Contaminante <select required disabled={cargando} value={form.contaminanteId} onChange={(e) => cambiar('contaminanteId', e.target.value)}>
        <option value="">Selecciona un contaminante</option>
        {contaminantes.map((c) => <option key={c.id} value={c.id}>{c.codigo} ({c.unidad})</option>)}
      </select></label>
      <label>Estación <select disabled={cargando} value={form.estacionId} onChange={(e) => cambiar('estacionId', e.target.value)}>
        <option value="">Todas las estaciones</option>
        {estaciones.map((e) => <option key={e.id} value={e.id}>{e.nombre} ({e.codigo})</option>)}
      </select></label>
      {modo === 'serie' ? <>
        {campoFecha('desde', 'Desde')}{campoFecha('hasta', 'Hasta')}
        <label>Agrupación <select disabled={cargando} value={form.agrupacion} onChange={(e) => cambiar('agrupacion', e.target.value)}>
          <option value="DIA">Día</option><option value="SEMANA">Semana</option><option value="MES">Mes</option><option value="ANIO">Año</option>
        </select></label>
      </> : <>
        {campoFecha('periodoADesde', 'Periodo A desde')}{campoFecha('periodoAHasta', 'Periodo A hasta')}
        {campoFecha('periodoBDesde', 'Periodo B desde')}{campoFecha('periodoBHasta', 'Periodo B hasta')}
      </>}
      <button type="submit" disabled={cargando}>{cargando ? 'Consultando…' : 'Analizar'}</button>
    </form>
    {error && <p className="falla" role="alert">{error}</p>}
    {resultado && modo === 'serie' && (resultado.serie.length === 0 ? <p>Sin mediciones para los filtros seleccionados.</p> : <>
      <p>Cantidad total: {resultado.metadata.cantidadTotal} · Mínimo: {numero(resultado.metadata.minimo)} ·
        Máximo: {numero(resultado.metadata.maximo)} · Promedio general: {numero(resultado.metadata.promedio)} {resultado.metadata.unidad}</p>
      <Grafica serie={resultado.serie} unidad={resultado.metadata.unidad} />
      <div className="tabla-contenedor"><table>
        <thead><tr><th>Periodo UTC</th><th>Cantidad</th><th>Mínimo</th><th>Máximo</th><th>Promedio ({resultado.metadata.unidad})</th><th>Clasificación</th></tr></thead>
        <tbody>{resultado.serie.map((p) => <tr key={p.inicioPeriodo}>
          <td>{fechaUtc(p.inicioPeriodo)}</td><td>{p.cantidadMediciones}</td><td>{numero(p.minimo)}</td>
          <td>{numero(p.maximo)}</td><td>{numero(p.promedio)}</td><td>{p.clasificacion}</td>
        </tr>)}</tbody>
      </table></div>
    </>)}
    {resultado && modo === 'comparacion' && <>
      <Resumen titulo="Periodo A" stats={resultado.periodoA.estadisticas} unidad={resultado.unidad} />
      <Resumen titulo="Periodo B" stats={resultado.periodoB.estadisticas} unidad={resultado.unidad} />
      <p>Diferencia de promedio: {numero(resultado.diferenciaPromedio)} {resultado.unidad}</p>
      <p>Variación porcentual: {resultado.variacionPorcentual == null ? 'No disponible' : `${numero(resultado.variacionPorcentual)} %`}</p>
      {resultado.variacionPorcentual != null && resultado.periodoA.estadisticas.promedio > 0 && <p>{resultado.variacionPorcentual === 0
        ? 'No hubo cambio respecto al Periodo A.'
        : `Periodo B ${resultado.variacionPorcentual > 0 ? 'aumentó' : 'disminuyó'} ${numero(Math.abs(resultado.variacionPorcentual))}% respecto al Periodo A.`}</p>}
    </>}
  </main>
}
