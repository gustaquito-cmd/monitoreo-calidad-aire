import { useState } from 'react'
import { api } from './api'

export default function Importaciones() {
  const [tipo, setTipo] = useState('estaciones')
  const [archivo, setArchivo] = useState(null)
  const [resultado, setResultado] = useState(null)
  const [error, setError] = useState('')
  const [cargando, setCargando] = useState(false)

  async function importar(event) {
    event.preventDefault()
    if (!archivo) return
    setResultado(null)
    setError('')
    const datos = new FormData()
    datos.append('archivo', archivo)
    setCargando(true)
    try {
      setResultado(await api(`/api/importaciones/${tipo}/csv`, { method: 'POST', body: datos }))
    } catch (e) {
      setError(e.status === 401 ? 'La sesión ya no es válida. Vuelve a iniciar sesión.'
        : e.status === 403 ? 'No tienes permiso para importar datos.'
          : e.status === 413 ? 'El archivo supera el límite de 512 KiB.'
            : e.status === 400 ? e.message : 'No se pudo importar el archivo.')
    } finally { setCargando(false) }
  }

  return <main className="estaciones">
    <h2>Importar datos</h2>
    <p>CSV UTF-8, hasta 512 KiB y 10.000 filas. Las fechas deben incluir zona horaria y se almacenan en UTC.</p>
    <form className="estacion-form" onSubmit={importar}>
      <label>Tipo de datos
        <select value={tipo} disabled={cargando} onChange={(e) => { setTipo(e.target.value); setResultado(null); setError('') }}>
          <option value="estaciones">Estaciones</option>
          <option value="mediciones">Mediciones</option>
        </select>
      </label>
      <label>Archivo CSV <input required type="file" accept=".csv,text/csv" disabled={cargando}
        onChange={(e) => { setArchivo(e.target.files[0] || null); setResultado(null); setError('') }} /></label>
      {archivo && <p>Archivo: {archivo.name}</p>}
      <button disabled={cargando || !archivo} type="submit">{cargando ? 'Importando…' : 'Importar CSV'}</button>
    </form>
    <p>Formato esperado:</p>
    {tipo === 'estaciones'
      ? <pre>{'codigo,nombre,latitud,longitud,elevacion\nEST01,Estación Centro,19.43,-99.13,2240'}</pre>
      : <pre>{'estacion_codigo,contaminante_codigo,valor,fecha_hora\nEST01,PM2_5,12.3,2025-01-01T12:00:00Z'}</pre>}
    {error && <p role="alert" className="falla">{error}</p>}
    {resultado && <>
      <p>Total: {resultado.totalFilas} · Importadas: {resultado.importadas} · Rechazadas: {resultado.rechazadas}</p>
      {resultado.errores.length > 0 && <div className="tabla-contenedor"><table>
        <thead><tr><th>Fila</th><th>Campo</th><th>Mensaje</th></tr></thead>
        <tbody>{resultado.errores.map((e, i) => <tr key={i}><td>{e.fila}</td><td>{e.campo}</td><td>{e.mensaje}</td></tr>)}</tbody>
      </table></div>}
    </>}
  </main>
}
