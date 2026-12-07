import { useEffect, useRef, useState } from 'react'
import { api, apiArchivo } from './api'
import { fechaUtc, Grafica, numero } from './Temporal'

export default function Reportes() {
  const [contaminantes, setContaminantes] = useState([])
  const [estaciones, setEstaciones] = useState([])
  const [filtro, setFiltro] = useState({ contaminanteId: '', estacionId: '', desde: '', hasta: '' })
  const [parametros, setParametros] = useState(null)
  const [reporte, setReporte] = useState(null)
  const [error, setError] = useState('')
  const [cargando, setCargando] = useState(false)
  const [exportando, setExportando] = useState(false)
  const solicitud = useRef(null)
  const descarga = useRef(null)

  useEffect(() => {
    const abort = new AbortController()
    Promise.all([api('/api/contaminantes', { signal: abort.signal }), api('/api/estaciones', { signal: abort.signal })])
      .then(([c, e]) => { setContaminantes(c); setEstaciones(e) })
      .catch((e) => { if (e.name !== 'AbortError') setError('No se pudieron cargar los filtros.') })
    return () => { abort.abort(); solicitud.current?.abort(); descarga.current?.abort() }
  }, [])

  function cambiar(campo, valor) {
    setFiltro((actual) => ({ ...actual, [campo]: valor }))
    setReporte(null)
    setParametros(null)
    setError('')
  }

  async function consultar(params, page) {
    const abort = new AbortController()
    solicitud.current?.abort()
    solicitud.current = abort
    setCargando(true)
    setError('')
    try {
      const datos = await api(`/api/reportes/calidad-aire?${params}&page=${page}`, { signal: abort.signal })
      if (!abort.signal.aborted) { setReporte(datos); setParametros(params) }
    } catch (e) {
      if (!abort.signal.aborted) setError(e.status === 400 ? 'Revisa los filtros y las fechas.'
        : e.status === 404 ? 'La estación o el contaminante no existe.'
          : e.status === 401 ? 'La sesión ya no es válida. Vuelve a iniciar sesión.'
            : 'No se pudo generar el reporte.')
    } finally { if (!abort.signal.aborted) setCargando(false) }
  }

  function generar(event) {
    event.preventDefault()
    setError('')
    if (new Date(filtro.desde) > new Date(filtro.hasta)) {
      setError('La fecha inicial debe ser anterior o igual a la fecha final.')
      return
    }
    const params = new URLSearchParams({ contaminanteId: filtro.contaminanteId,
      desde: new Date(filtro.desde).toISOString(), hasta: new Date(filtro.hasta).toISOString() })
    if (filtro.estacionId) params.set('estacionId', filtro.estacionId)
    consultar(params.toString(), 0)
  }

  async function exportar() {
    const abort = new AbortController()
    descarga.current = abort
    setExportando(true)
    setError('')
    try {
      const { blob, disposition } = await apiArchivo(`/api/reportes/calidad-aire.csv?${parametros}`, { signal: abort.signal })
      if (abort.signal.aborted) return
      const url = URL.createObjectURL(blob)
      const link = document.createElement('a')
      link.href = url
      link.download = disposition?.match(/filename="?([^";]+)"?/i)?.[1] || 'reporte.csv'
      link.click()
      setTimeout(() => URL.revokeObjectURL(url), 1000)
    } catch (e) {
      if (!abort.signal.aborted) setError(e.status === 400
        ? 'El reporte excede el límite máximo de exportación; reduzca el rango de fechas o seleccione una estación.'
        : e.status === 401 ? 'La sesión ya no es válida. Vuelve a iniciar sesión.'
          : 'No se pudo exportar el CSV.')
    } finally { if (!abort.signal.aborted) setExportando(false) }
  }

  return <main className="estaciones">
    <h2>Reportes</h2>
    <p>Las fechas de entrada se interpretan en hora local; el reporte y la serie usan UTC.</p>
    <form className="filtros-analisis" onSubmit={generar}>
      <label>Contaminante <select required disabled={cargando || exportando} value={filtro.contaminanteId} onChange={(e) => cambiar('contaminanteId', e.target.value)}>
        <option value="">Selecciona un contaminante</option>
        {contaminantes.map((c) => <option key={c.id} value={c.id}>{c.codigo} ({c.unidad})</option>)}
      </select></label>
      <label>Estación <select disabled={cargando || exportando} value={filtro.estacionId} onChange={(e) => cambiar('estacionId', e.target.value)}>
        <option value="">Todas las estaciones</option>
        {estaciones.map((e) => <option key={e.id} value={e.id}>{e.nombre} ({e.codigo})</option>)}
      </select></label>
      <label>Desde <input required type="datetime-local" disabled={cargando || exportando} value={filtro.desde} onChange={(e) => cambiar('desde', e.target.value)} /></label>
      <label>Hasta <input required type="datetime-local" disabled={cargando || exportando} value={filtro.hasta} onChange={(e) => cambiar('hasta', e.target.value)} /></label>
      <button type="submit" disabled={cargando || exportando}>{cargando ? 'Generando…' : 'Generar reporte'}</button>
    </form>
    {error && <p className="falla" role="alert">{error}</p>}
    {reporte && <>
      <h3>Resumen: {reporte.metadata.codigo} — {reporte.metadata.nombre}</h3>
      <p>Mediciones: {reporte.resumen.cantidad} · Estaciones incluidas: {reporte.metadata.cantidadEstaciones}</p>
      {reporte.resumen.cantidad === 0 ? <p>Sin mediciones para los filtros seleccionados.</p> : <>
        <p>Mínimo: {numero(reporte.resumen.minimo)} · Máximo: {numero(reporte.resumen.maximo)} · Promedio: {numero(reporte.resumen.promedio)} {reporte.metadata.unidad}</p>
        <p>Clasificación: {reporte.resumen.clasificacion} · Primera: {fechaUtc(reporte.resumen.primeraMedicion)} · Última: {fechaUtc(reporte.resumen.ultimaMedicion)}</p>
        <h3>Por estación</h3>
        <div className="tabla-contenedor"><table><thead><tr><th>Estación</th><th>Cantidad</th><th>Mínimo</th><th>Máximo</th><th>Promedio ({reporte.metadata.unidad})</th><th>Clasificación</th></tr></thead>
          <tbody>{reporte.porEstacion.map((e) => <tr key={e.estacionId}><td>{e.nombre} ({e.codigo})</td><td>{e.cantidad}</td><td>{numero(e.minimo)}</td><td>{numero(e.maximo)}</td><td>{numero(e.promedio)}</td><td>{e.clasificacion}</td></tr>)}</tbody>
        </table></div>
        <h3>Evolución — {reporte.agrupacionUtilizada}</h3>
        <Grafica serie={reporte.serie} unidad={reporte.metadata.unidad} />
        <div className="tabla-contenedor"><table><thead><tr><th>Periodo UTC</th><th>Cantidad</th><th>Promedio ({reporte.metadata.unidad})</th><th>Clasificación</th></tr></thead>
          <tbody>{reporte.serie.map((p) => <tr key={p.inicioPeriodo}><td>{fechaUtc(p.inicioPeriodo)}</td><td>{p.cantidadMediciones}</td><td>{numero(p.promedio)}</td><td>{p.clasificacion}</td></tr>)}</tbody>
        </table></div>
        <h3>Detalle de mediciones</h3>
        <div className="tabla-contenedor"><table><thead><tr><th>Fecha UTC</th><th>Estación</th><th>Valor ({reporte.metadata.unidad})</th><th>Clasificación</th></tr></thead>
          <tbody>{reporte.detalle.mediciones.map((m) => <tr key={m.medicionId}><td>{fechaUtc(m.fechaHora)}</td><td>{m.estacionNombre} ({m.estacionCodigo})</td><td>{numero(m.valor)}</td><td>{m.clasificacion}</td></tr>)}</tbody>
        </table></div>
        <p>Página {reporte.detalle.page + 1} de {reporte.detalle.totalPages}</p>
        <button type="button" disabled={cargando || exportando || reporte.detalle.page === 0} onClick={() => consultar(parametros, reporte.detalle.page - 1)}>Anterior</button>{' '}
        <button type="button" disabled={cargando || exportando || reporte.detalle.page + 1 >= reporte.detalle.totalPages} onClick={() => consultar(parametros, reporte.detalle.page + 1)}>Siguiente</button>
      </>}
      <p><button type="button" disabled={cargando || exportando} onClick={exportar}>{exportando ? 'Exportando…' : 'Exportar CSV'}</button></p>
    </>}
  </main>
}
