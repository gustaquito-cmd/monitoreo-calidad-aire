import { useEffect, useState } from 'react'
import { api } from './api'

const vacia = { codigo: '', nombre: '', descripcion: '', latitud: '', longitud: '', elevacion: '', zonaId: '' }

function mensaje(error) {
  if (error.status === 401) return 'La sesión ya no es válida. Vuelve a iniciar sesión.'
  if (error.status === 403) return 'No tienes permiso para realizar esta acción.'
  if (error.status === 404) return 'La estación o la zona no existe.'
  if (error.status === 409) return 'El código de estación ya existe.'
  if (error.status === 400) return 'Revisa los datos de la estación.'
  return 'No se pudo completar la operación. Inténtalo de nuevo.'
}

export default function Estaciones({ rol }) {
  const [estaciones, setEstaciones] = useState([])
  const [form, setForm] = useState(vacia)
  const [editando, setEditando] = useState(null)
  const [cargando, setCargando] = useState(true)
  const [guardando, setGuardando] = useState(false)
  const [error, setError] = useState('')
  const puedeEditar = rol === 'ADMIN' || rol === 'TECNICO'

  async function cargar() {
    setCargando(true)
    try {
      setEstaciones(await api('/api/estaciones'))
      setError('')
    } catch (e) {
      setError(mensaje(e))
    } finally {
      setCargando(false)
    }
  }

  useEffect(() => { cargar() }, [])

  function editar(estacion) {
    setEditando(estacion.id)
    setForm({
      codigo: estacion.codigo, nombre: estacion.nombre, descripcion: estacion.descripcion ?? '',
      latitud: String(estacion.latitud), longitud: String(estacion.longitud),
      elevacion: estacion.elevacion == null ? '' : String(estacion.elevacion),
      zonaId: estacion.zonaId == null ? '' : String(estacion.zonaId)
    })
    setError('')
  }

  async function guardar(event) {
    event.preventDefault()
    setGuardando(true)
    setError('')
    try {
      const datos = {
        ...form, latitud: Number(form.latitud), longitud: Number(form.longitud),
        elevacion: form.elevacion === '' ? null : Number(form.elevacion),
        zonaId: form.zonaId === '' ? null : Number(form.zonaId)
      }
      await api(editando === null ? '/api/estaciones' : `/api/estaciones/${editando}`, {
        method: editando === null ? 'POST' : 'PUT', body: JSON.stringify(datos)
      })
      setForm(vacia)
      setEditando(null)
      await cargar()
    } catch (e) {
      setError(mensaje(e))
    } finally {
      setGuardando(false)
    }
  }

  async function cambiarEstado(estacion) {
    setGuardando(true)
    setError('')
    try {
      await api(`/api/estaciones/${estacion.id}/estado`, {
        method: 'PATCH', body: JSON.stringify({ activa: !estacion.activa })
      })
      await cargar()
    } catch (e) {
      setError(mensaje(e))
    } finally {
      setGuardando(false)
    }
  }

  return (
    <main className="estaciones">
      <h2>Estaciones de monitoreo</h2>
      {error && <p className="falla" role="alert">{error}</p>}
      {cargando ? <p>Cargando estaciones…</p> : estaciones.length === 0 ? <p>No hay estaciones registradas.</p> : (
        <div className="tabla-contenedor">
          <table>
            <thead><tr><th>Código</th><th>Nombre</th><th>Latitud</th><th>Longitud</th><th>Elevación</th><th>Estado</th><th>Zona</th>{puedeEditar && <th>Acciones</th>}</tr></thead>
            <tbody>{estaciones.map((estacion) => (
              <tr key={estacion.id}>
                <td>{estacion.codigo}</td><td>{estacion.nombre}</td><td>{estacion.latitud}</td><td>{estacion.longitud}</td>
                <td>{estacion.elevacion ?? '—'}</td><td>{estacion.activa ? 'Activa' : 'Inactiva'}</td><td>{estacion.zonaId ?? '—'}</td>
                {puedeEditar && <td>
                  <button type="button" disabled={guardando} onClick={() => editar(estacion)}>Editar</button>{' '}
                  {rol === 'ADMIN' && <button type="button" disabled={guardando} onClick={() => cambiarEstado(estacion)}>
                    {estacion.activa ? 'Desactivar' : 'Activar'}
                  </button>}
                </td>}
              </tr>
            ))}</tbody>
          </table>
        </div>
      )}
      {puedeEditar && <form className="estacion-form" onSubmit={guardar}>
        <h3>{editando === null ? 'Nueva estación' : 'Editar estación'}</h3>
        <label>Código <input required maxLength={30} value={form.codigo} onChange={(e) => setForm({ ...form, codigo: e.target.value })} /></label>
        <label>Nombre <input required maxLength={150} value={form.nombre} onChange={(e) => setForm({ ...form, nombre: e.target.value })} /></label>
        <label>Descripción <textarea value={form.descripcion} onChange={(e) => setForm({ ...form, descripcion: e.target.value })} /></label>
        <label>Latitud <input required type="number" step="any" min="-90" max="90" value={form.latitud} onChange={(e) => setForm({ ...form, latitud: e.target.value })} /></label>
        <label>Longitud <input required type="number" step="any" min="-180" max="180" value={form.longitud} onChange={(e) => setForm({ ...form, longitud: e.target.value })} /></label>
        <label>Elevación (msnm) <input type="number" step="any" value={form.elevacion} onChange={(e) => setForm({ ...form, elevacion: e.target.value })} /></label>
        <label>ID de zona (opcional) <input type="number" min="1" step="1" value={form.zonaId} onChange={(e) => setForm({ ...form, zonaId: e.target.value })} /></label>
        <div><button disabled={guardando} type="submit">{editando === null ? 'Crear' : 'Guardar'}</button>{' '}
          {editando !== null && <button type="button" onClick={() => { setEditando(null); setForm(vacia); setError('') }}>Cancelar</button>}
        </div>
      </form>}
    </main>
  )
}
