import { useState } from 'react'
import { api } from './api'

const formatos = {
  'estaciones-csv': { titulo: 'Estaciones CSV', ruta: 'estaciones/csv', accept: '.csv,text/csv', nombre: 'CSV',
    ejemplo: 'codigo,nombre,latitud,longitud,elevacion\nEST01,Estación Centro,19.43,-99.13,2240' },
  'estaciones-excel': { titulo: 'Estaciones Excel', ruta: 'estaciones/excel', accept: '.xlsx', nombre: 'Excel',
    ejemplo: 'Primera hoja: codigo | nombre | latitud | longitud | elevacion' },
  'mediciones-csv': { titulo: 'Mediciones CSV', ruta: 'mediciones/csv', accept: '.csv,text/csv', nombre: 'CSV',
    ejemplo: 'estacion_codigo,contaminante_codigo,valor,fecha_hora\nEST01,PM2_5,12.3,2025-01-01T12:00:00Z' },
  'mediciones-excel': { titulo: 'Mediciones Excel', ruta: 'mediciones/excel', accept: '.xlsx', nombre: 'Excel',
    ejemplo: 'Primera hoja: estacion_codigo | contaminante_codigo | valor | fecha_hora' },
  'zonas-geojson': { titulo: 'Zonas GeoJSON', ruta: 'zonas/geojson', accept: '.geojson,.json,application/geo+json,application/json', nombre: 'GeoJSON',
    ejemplo: '{"type":"Feature","properties":{"nombre":"Zona ejemplo"},"geometry":{"type":"Polygon","coordinates":[[[-99,19],[-98,19],[-98,20],[-99,19]]]}}' },
}

export default function Importaciones() {
  const [tipo, setTipo] = useState('estaciones-csv')
  const [archivo, setArchivo] = useState(null)
  const [resultado, setResultado] = useState(null)
  const [error, setError] = useState('')
  const [cargando, setCargando] = useState(false)
  const formato = formatos[tipo]

  async function importar(event) {
    event.preventDefault()
    if (!archivo) return
    setResultado(null)
    setError('')
    const datos = new FormData()
    datos.append('archivo', archivo)
    setCargando(true)
    try {
      setResultado(await api(`/api/importaciones/${formato.ruta}`, { method: 'POST', body: datos }))
    } catch (e) {
      setError(e.status === 401 ? 'La sesión ya no es válida. Vuelve a iniciar sesión.'
        : e.status === 403 ? 'No tienes permiso para importar datos.'
          : e.status === 413 ? 'El archivo supera el límite de 512 KiB.'
            : e.status === 400 ? e.message : 'No se pudo importar el archivo.')
    } finally { setCargando(false) }
  }

  return <main className="estaciones">
    <h2>Importar datos</h2>
    <p>Hasta 512 KiB y 10.000 filas o elementos. Las fechas Excel se interpretan en UTC; las fechas de texto deben incluir zona horaria.</p>
    <form className="estacion-form" onSubmit={importar}>
      <label>Tipo de datos
        <select value={tipo} disabled={cargando} onChange={(e) => { setTipo(e.target.value); setArchivo(null); setResultado(null); setError('') }}>
          {Object.entries(formatos).map(([valor, opcion]) => <option key={valor} value={valor}>{opcion.titulo}</option>)}
        </select>
      </label>
      <label>Archivo {formato.nombre} <input key={tipo} required type="file" accept={formato.accept} disabled={cargando}
        onChange={(e) => { setArchivo(e.target.files[0] || null); setResultado(null); setError('') }} /></label>
      {archivo && <p>Archivo: {archivo.name}</p>}
      <button disabled={cargando || !archivo} type="submit">{cargando ? 'Importando…' : `Importar ${formato.nombre}`}</button>
    </form>
    <p>Formato esperado:</p>
    <pre>{formato.ejemplo}</pre>
    {error && <p role="alert" className="falla">{error}</p>}
    {resultado && <>
      <p>Total: {resultado.totalFilas} · Importadas: {resultado.importadas} · Rechazadas: {resultado.rechazadas}</p>
      {resultado.errores.length > 0 && <div className="tabla-contenedor"><table>
        <thead><tr><th>{tipo === 'zonas-geojson' ? 'Feature' : 'Fila'}</th><th>Campo</th><th>Mensaje</th></tr></thead>
        <tbody>{resultado.errores.map((e, i) => <tr key={i}><td>{e.fila}</td><td>{e.campo}</td><td>{e.mensaje}</td></tr>)}</tbody>
      </table></div>}
    </>}
  </main>
}
