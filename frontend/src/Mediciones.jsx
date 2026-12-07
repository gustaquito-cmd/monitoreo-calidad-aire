import { useEffect, useState } from 'react'
import { api } from './api'

const vacia = { estacionId: '', contaminanteId: '', valor: '', fechaHora: '' }
const filtrosVacios = { estacionId: '', contaminanteId: '', desde: '', hasta: '' }

function errorMensaje(error) {
  if (error.status === 401) return 'La sesión ya no es válida. Vuelve a iniciar sesión.'
  if (error.status === 403) return 'No tienes permiso para realizar esta acción.'
  if (error.status === 404) return 'La medición, estación o contaminante no existe.'
  if (error.status === 400) return 'Revisa los datos, las fechas y que la estación esté activa.'
  return 'No se pudo completar la operación. Inténtalo de nuevo.'
}

function fechaLocal(utc) {
  const fecha = new Date(utc)
  const local = new Date(fecha.getTime() - fecha.getTimezoneOffset() * 60000)
  return local.toISOString().slice(0, 23)
}

export default function Mediciones({ rol }) {
  const [estaciones, setEstaciones] = useState([])
  const [contaminantes, setContaminantes] = useState([])
  const [mediciones, setMediciones] = useState([])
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
      if (filtro.contaminanteId) params.set('contaminanteId', filtro.contaminanteId)
      if (filtro.desde) params.set('desde', new Date(filtro.desde).toISOString())
      if (filtro.hasta) params.set('hasta', new Date(filtro.hasta).toISOString())
      const [lista, estacionesLista, contaminantesLista] = await Promise.all([
        api(`/api/mediciones?${params}`), api('/api/estaciones'), api('/api/contaminantes')
      ])
      setMediciones(lista)
      setEstaciones(estacionesLista)
      setContaminantes(contaminantesLista)
      setError('')
    } catch (e) {
      setError(errorMensaje(e))
    } finally {
      setCargando(false)
    }
  }

  useEffect(() => { cargar(filtrosVacios) }, [])

  function editar(medicion) {
    setEditando(medicion.id)
    setFechaOriginal(medicion.fechaHora)
    setForm({ estacionId: String(medicion.estacionId), contaminanteId: String(medicion.contaminanteId),
      valor: String(medicion.valor), fechaHora: fechaLocal(medicion.fechaHora) })
    setError('')
  }

  async function guardar(event) {
    event.preventDefault()
    setGuardando(true)
    setError('')
    try {
      await api(editando === null ? '/api/mediciones' : `/api/mediciones/${editando}`, {
        method: editando === null ? 'POST' : 'PUT',
        body: JSON.stringify({ estacionId: Number(form.estacionId), contaminanteId: Number(form.contaminanteId),
          valor: Number(form.valor), fechaHora: fechaOriginal && form.fechaHora === fechaLocal(fechaOriginal)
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

  async function eliminar(medicion) {
    if (!window.confirm('¿Eliminar esta medición permanentemente?')) return
    setGuardando(true)
    setError('')
    try {
      await api(`/api/mediciones/${medicion.id}`, { method: 'DELETE' })
      await cargar(filtros)
    } catch (e) {
      setError(errorMensaje(e))
    } finally {
      setGuardando(false)
    }
  }

  return (
    <main className="estaciones">
      <h2>Mediciones</h2>
      {error && <p className="falla" role="alert">{error}</p>}
      <form className="estacion-form" onSubmit={(e) => { e.preventDefault(); cargar(filtros) }}>
        <h3>Filtros</h3>
        <label>Filtrar estación <select value={filtros.estacionId} onChange={(e) => setFiltros({ ...filtros, estacionId: e.target.value })}>
          <option value="">Todas</option>{estaciones.map((s) => <option key={s.id} value={s.id}>{s.nombre} ({s.codigo})</option>)}
        </select></label>
        <label>Filtrar contaminante <select value={filtros.contaminanteId} onChange={(e) => setFiltros({ ...filtros, contaminanteId: e.target.value })}>
          <option value="">Todos</option>{contaminantes.map((c) => <option key={c.id} value={c.id}>{c.codigo}</option>)}
        </select></label>
        <label>Desde <input type="datetime-local" value={filtros.desde} onChange={(e) => setFiltros({ ...filtros, desde: e.target.value })} /></label>
        <label>Hasta <input type="datetime-local" value={filtros.hasta} onChange={(e) => setFiltros({ ...filtros, hasta: e.target.value })} /></label>
        <div><button type="submit">Aplicar filtros</button>{' '}
          <button type="button" onClick={() => { setFiltros(filtrosVacios); cargar(filtrosVacios) }}>Limpiar filtros</button></div>
      </form>
      {cargando ? <p>Cargando mediciones…</p> : mediciones.length === 0 ? <p>No hay mediciones para los filtros seleccionados.</p> : (
        <div className="tabla-contenedor">
          <table>
            <thead><tr><th>Estación</th><th>Contaminante</th><th>Valor</th><th>Unidad</th><th>Fecha y hora local</th><th>Registrador</th>{puedeEditar && <th>Acciones</th>}</tr></thead>
            <tbody>{mediciones.map((m) => <tr key={m.id}>
              <td>{m.estacionNombre}</td><td>{m.contaminanteCodigo}</td><td>{m.valor}</td><td>{m.unidad}</td>
              <td>{new Date(m.fechaHora).toLocaleString()}</td><td>{m.registradorNombre ?? '—'}</td>
              {puedeEditar && <td><button type="button" disabled={guardando} onClick={() => editar(m)}>Editar</button>{' '}
                {rol === 'ADMIN' && <button type="button" disabled={guardando} onClick={() => eliminar(m)}>Eliminar</button>}</td>}
            </tr>)}</tbody>
          </table>
        </div>
      )}
      {puedeEditar && <form className="estacion-form" onSubmit={guardar}>
        <h3>{editando === null ? 'Nueva medición' : 'Editar medición'}</h3>
        <label>Estación <select required value={form.estacionId} onChange={(e) => setForm({ ...form, estacionId: e.target.value })}>
          <option value="">Selecciona una estación</option>
          {estaciones.filter((s) => s.activa || (editando !== null && String(s.id) === form.estacionId))
            .map((s) => <option key={s.id} value={s.id}>{s.nombre} ({s.codigo}){s.activa ? '' : ' — inactiva'}</option>)}
        </select></label>
        <label>Contaminante <select required value={form.contaminanteId} onChange={(e) => setForm({ ...form, contaminanteId: e.target.value })}>
          <option value="">Selecciona un contaminante</option>
          {contaminantes.map((c) => <option key={c.id} value={c.id}>{c.codigo} ({c.unidad})</option>)}
        </select></label>
        <label>Valor <input required type="number" step="any" value={form.valor} onChange={(e) => setForm({ ...form, valor: e.target.value })} /></label>
        <label>Fecha y hora local <input required type="datetime-local" step="0.001" value={form.fechaHora} onChange={(e) => setForm({ ...form, fechaHora: e.target.value })} /></label>
        <div><button type="submit" disabled={guardando}>{editando === null ? 'Crear' : 'Guardar'}</button>{' '}
          {editando !== null && <button type="button" onClick={() => { setEditando(null); setFechaOriginal(null); setForm(vacia); setError('') }}>Cancelar</button>}</div>
      </form>}
    </main>
  )
}
