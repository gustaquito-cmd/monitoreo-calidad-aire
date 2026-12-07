import { useEffect, useState } from 'react'
import { api } from './api'
import { fechaLocal } from './fechas'

const vacia = { estacionId: '', temperatura: '', velocidadViento: '', direccionViento: '', fechaHora: '' }
const filtrosVacios = { estacionId: '', desde: '', hasta: '' }

function errorMensaje(error) {
  if (error.status === 401) return 'La sesión ya no es válida. Vuelve a iniciar sesión.'
  if (error.status === 403) return 'No tienes permiso para realizar esta acción.'
  if (error.status === 404) return 'La observación o estación no existe.'
  if (error.status === 400) return 'Revisa los datos, las fechas y que la estación esté activa.'
  return 'No se pudo completar la operación. Inténtalo de nuevo.'
}

export default function Meteorologia({ rol }) {
  const [estaciones, setEstaciones] = useState([])
  const [observaciones, setObservaciones] = useState([])
  const [form, setForm] = useState(vacia)
  const [filtros, setFiltros] = useState(filtrosVacios)
  const [editando, setEditando] = useState(null)
  const [fechaOriginal, setFechaOriginal] = useState(null)
  const [cargando, setCargando] = useState(true)
  const [guardando, setGuardando] = useState(false)
  const [error, setError] = useState('')
  const puedeEditar = rol === 'ADMIN' || rol === 'TECNICO'

  async function cargar(filtro) {
    setCargando(true)
    try {
      const params = new URLSearchParams()
      if (filtro.estacionId) params.set('estacionId', filtro.estacionId)
      if (filtro.desde) params.set('desde', new Date(filtro.desde).toISOString())
      if (filtro.hasta) params.set('hasta', new Date(filtro.hasta).toISOString())
      const [lista, estacionesLista] = await Promise.all([
        api(`/api/meteorologia?${params}`), api('/api/estaciones')
      ])
      setObservaciones(lista)
      setEstaciones(estacionesLista)
      setError('')
    } catch (e) {
      setError(errorMensaje(e))
    } finally {
      setCargando(false)
    }
  }

  useEffect(() => { cargar(filtrosVacios) }, [])

  function editar(observacion) {
    setEditando(observacion.id)
    setFechaOriginal(observacion.fechaHora)
    setForm({ estacionId: String(observacion.estacionId),
      temperatura: observacion.temperatura == null ? '' : String(observacion.temperatura),
      velocidadViento: observacion.velocidadViento == null ? '' : String(observacion.velocidadViento),
      direccionViento: observacion.direccionViento == null ? '' : String(observacion.direccionViento),
      fechaHora: fechaLocal(observacion.fechaHora) })
    setError('')
  }

  async function guardar(event) {
    event.preventDefault()
    const campos = [form.temperatura, form.velocidadViento, form.direccionViento]
    if (campos.every((valor) => valor === '') || campos.some((valor) => valor !== '' && !Number.isFinite(Number(valor)))) {
      setError('Ingresa al menos un dato meteorológico numérico y finito.')
      return
    }
    setGuardando(true)
    setError('')
    try {
      const numero = (valor) => valor === '' ? null : Number(valor)
      await api(editando === null ? '/api/meteorologia' : `/api/meteorologia/${editando}`, {
        method: editando === null ? 'POST' : 'PUT',
        body: JSON.stringify({ estacionId: Number(form.estacionId), temperatura: numero(form.temperatura),
          velocidadViento: numero(form.velocidadViento), direccionViento: numero(form.direccionViento),
          fechaHora: fechaOriginal && form.fechaHora === fechaLocal(fechaOriginal)
            ? fechaOriginal : new Date(form.fechaHora).toISOString() })
      })
      setEditando(null)
      setFechaOriginal(null)
      setForm(vacia)
      await cargar(filtros)
    } catch (e) {
      setError(errorMensaje(e))
    } finally {
      setGuardando(false)
    }
  }

  async function eliminar(observacion) {
    if (!window.confirm('¿Eliminar esta observación permanentemente?')) return
    setGuardando(true)
    setError('')
    try {
      await api(`/api/meteorologia/${observacion.id}`, { method: 'DELETE' })
      await cargar(filtros)
    } catch (e) {
      setError(errorMensaje(e))
    } finally {
      setGuardando(false)
    }
  }

  return (
    <main className="estaciones">
      <h2>Meteorología</h2>
      {error && <p className="falla" role="alert">{error}</p>}
      <form className="estacion-form" onSubmit={(e) => { e.preventDefault(); cargar(filtros) }}>
        <h3>Filtros</h3>
        <label>Filtrar estación <select value={filtros.estacionId} onChange={(e) => setFiltros({ ...filtros, estacionId: e.target.value })}>
          <option value="">Todas</option>{estaciones.map((s) => <option key={s.id} value={s.id}>{s.nombre} ({s.codigo})</option>)}
        </select></label>
        <label>Desde <input type="datetime-local" value={filtros.desde} onChange={(e) => setFiltros({ ...filtros, desde: e.target.value })} /></label>
        <label>Hasta <input type="datetime-local" value={filtros.hasta} onChange={(e) => setFiltros({ ...filtros, hasta: e.target.value })} /></label>
        <div><button type="submit">Aplicar filtros</button>{' '}
          <button type="button" onClick={() => { setFiltros(filtrosVacios); cargar(filtrosVacios) }}>Limpiar filtros</button></div>
      </form>
      {cargando ? <p>Cargando observaciones…</p> : observaciones.length === 0 ? <p>No hay observaciones para los filtros seleccionados.</p> : (
        <div className="tabla-contenedor"><table>
          <thead><tr><th>Estación</th><th>Temperatura (°C)</th><th>Viento (m/s)</th><th>Dirección (°)</th><th>Fecha y hora local</th>{puedeEditar && <th>Acciones</th>}</tr></thead>
          <tbody>{observaciones.map((o) => <tr key={o.id}>
            <td>{o.estacionNombre}</td><td>{o.temperatura ?? '—'}</td><td>{o.velocidadViento ?? '—'}</td>
            <td>{o.direccionViento ?? '—'}</td><td>{new Date(o.fechaHora).toLocaleString()}</td>
            {puedeEditar && <td><button type="button" disabled={guardando} onClick={() => editar(o)}>Editar</button>{' '}
              {rol === 'ADMIN' && <button type="button" disabled={guardando} onClick={() => eliminar(o)}>Eliminar</button>}</td>}
          </tr>)}</tbody>
        </table></div>
      )}
      {puedeEditar && <form className="estacion-form" onSubmit={guardar}>
        <h3>{editando === null ? 'Nueva observación' : 'Editar observación'}</h3>
        <label>Estación <select required value={form.estacionId} onChange={(e) => setForm({ ...form, estacionId: e.target.value })}>
          <option value="">Selecciona una estación</option>
          {estaciones.filter((s) => s.activa || (editando !== null && String(s.id) === form.estacionId))
            .map((s) => <option key={s.id} value={s.id}>{s.nombre} ({s.codigo}){s.activa ? '' : ' — inactiva'}</option>)}
        </select></label>
        <p>Ingresa al menos un dato meteorológico.</p>
        <label>Temperatura (°C) <input type="number" step="any" value={form.temperatura} onChange={(e) => setForm({ ...form, temperatura: e.target.value })} /></label>
        <label>Velocidad del viento (m/s) <input type="number" min="0" step="any" value={form.velocidadViento} onChange={(e) => setForm({ ...form, velocidadViento: e.target.value })} /></label>
        <label>Dirección del viento (°) <input type="number" min="0" max="360" step="any" value={form.direccionViento} onChange={(e) => setForm({ ...form, direccionViento: e.target.value })} /></label>
        <label>Fecha y hora local <input required type="datetime-local" step="0.001" value={form.fechaHora} onChange={(e) => setForm({ ...form, fechaHora: e.target.value })} /></label>
        <div><button type="submit" disabled={guardando}>{editando === null ? 'Crear' : 'Guardar'}</button>{' '}
          {editando !== null && <button type="button" onClick={() => { setEditando(null); setFechaOriginal(null); setForm(vacia); setError('') }}>Cancelar</button>}</div>
      </form>}
    </main>
  )
}
