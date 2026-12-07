import { useEffect, useState } from 'react'
import { api } from './api'

const vacio = { contaminanteId: '', nivel: '', valorDesde: '', valorHasta: '', colorHex: '#808080' }

export default function Umbrales({ rol }) {
  const [umbrales, setUmbrales] = useState([])
  const [contaminantes, setContaminantes] = useState([])
  const [form, setForm] = useState(vacio)
  const [editando, setEditando] = useState(null)
  const [error, setError] = useState('')
  const [cargando, setCargando] = useState(true)
  const [guardando, setGuardando] = useState(false)

  async function cargar() {
    setCargando(true)
    try {
      const [lista, tipos] = await Promise.all([api('/api/umbrales'), api('/api/contaminantes')])
      setUmbrales(lista)
      setContaminantes(tipos)
      setError('')
    } catch (e) {
      setError(e.status === 401 ? 'La sesión ya no es válida. Vuelve a iniciar sesión.' : 'No se pudieron cargar los umbrales.')
    } finally { setCargando(false) }
  }
  useEffect(() => { cargar() }, [])

  async function guardar(event) {
    event.preventDefault()
    setGuardando(true)
    try {
      await api(editando === null ? '/api/umbrales' : `/api/umbrales/${editando}`, {
        method: editando === null ? 'POST' : 'PUT',
        body: JSON.stringify({ contaminanteId: Number(form.contaminanteId), nivel: form.nivel,
          valorDesde: Number(form.valorDesde), valorHasta: form.valorHasta === '' ? null : Number(form.valorHasta),
          colorHex: form.colorHex })
      })
      setForm(vacio)
      setEditando(null)
      await cargar()
    } catch (e) {
      setError(e.status === 409 ? 'El rango se solapa con otro umbral.' : 'No se pudo guardar. Revisa los datos y permisos.')
    } finally { setGuardando(false) }
  }

  async function eliminar(id) {
    if (!window.confirm('¿Eliminar este umbral?')) return
    setGuardando(true)
    try { await api(`/api/umbrales/${id}`, { method: 'DELETE' }); await cargar() }
    catch { setError('No se pudo eliminar el umbral.') }
    finally { setGuardando(false) }
  }

  return <main className="estaciones">
    <h2>Umbrales</h2>
    <p>Configuración propia, no implica una clasificación normativa. El límite inferior se incluye y el superior se excluye.</p>
    {error && <p className="falla" role="alert">{error}</p>}
    {cargando ? <p>Cargando umbrales…</p> : umbrales.length === 0 ? <p>No hay umbrales configurados.</p> :
      <div className="tabla-contenedor"><table>
        <thead><tr><th>Contaminante</th><th>Nivel</th><th>Desde (incluido)</th><th>Hasta (excluido)</th><th>Color</th>{rol === 'ADMIN' && <th>Acciones</th>}</tr></thead>
        <tbody>{umbrales.map((u) => <tr key={u.id}>
          <td>{contaminantes.find((c) => c.id === u.contaminanteId)?.codigo ?? u.contaminanteId}</td>
          <td>{u.nivel}</td><td>{u.valorDesde}</td><td>{u.valorHasta ?? 'Sin límite'}</td><td>{u.colorHex}</td>
          {rol === 'ADMIN' && <td><button type="button" disabled={guardando} onClick={() => {
            setEditando(u.id); setForm({ contaminanteId: String(u.contaminanteId), nivel: u.nivel,
              valorDesde: String(u.valorDesde), valorHasta: u.valorHasta == null ? '' : String(u.valorHasta), colorHex: u.colorHex })
          }}>Editar</button>{' '}<button type="button" disabled={guardando} onClick={() => eliminar(u.id)}>Eliminar</button></td>}
        </tr>)}</tbody>
      </table></div>}
    {rol === 'ADMIN' && <form className="estacion-form" onSubmit={guardar}>
      <h3>{editando === null ? 'Nuevo umbral' : 'Editar umbral'}</h3>
      <label>Contaminante <select required value={form.contaminanteId} onChange={(e) => setForm({ ...form, contaminanteId: e.target.value })}>
        <option value="">Selecciona un contaminante</option>{contaminantes.map((c) => <option key={c.id} value={c.id}>{c.codigo} ({c.unidad})</option>)}
      </select></label>
      <label>Nivel <input required maxLength="30" value={form.nivel} onChange={(e) => setForm({ ...form, nivel: e.target.value })} /></label>
      <label>Desde (incluido) <input required type="number" step="any" value={form.valorDesde} onChange={(e) => setForm({ ...form, valorDesde: e.target.value })} /></label>
      <label>Hasta (excluido; vacío sin límite) <input type="number" step="any" value={form.valorHasta} onChange={(e) => setForm({ ...form, valorHasta: e.target.value })} /></label>
      <label>Color <input required type="color" value={form.colorHex} onChange={(e) => setForm({ ...form, colorHex: e.target.value })} /></label>
      <div><button disabled={guardando} type="submit">Guardar</button>{' '}
        {editando !== null && <button type="button" onClick={() => { setEditando(null); setForm(vacio); setError('') }}>Cancelar</button>}</div>
    </form>}
  </main>
}
