import { useState } from 'react'
import FiltrosAnalisis from './FiltrosAnalisis'

export default function Analisis() {
  const [resultado, setResultado] = useState(null)
  return <main className="estaciones">
    <h2>Análisis</h2>
    <p>Selecciona un contaminante. Máximo 5000 mediciones; las fechas se interpretan en hora local.</p>
    <FiltrosAnalisis onResultado={setResultado} />
    {resultado && (resultado.cantidad === 0 ? <p>No hay mediciones para los filtros seleccionados.</p> : <>
      <p>Cantidad: {resultado.cantidad} · Mínimo: {resultado.minimo} · Máximo: {resultado.maximo} · Promedio: {resultado.promedio}</p>
      <div className="tabla-contenedor"><table>
        <thead><tr><th>Estación</th><th>Valor</th><th>Unidad</th><th>Fecha local</th><th>Clasificación configurada</th></tr></thead>
        <tbody>{resultado.mediciones.map((m) => <tr key={m.id}>
          <td>{m.estacion}</td><td>{m.valor}</td><td>{m.unidad}</td>
          <td>{new Date(m.fechaHora).toLocaleString()}</td><td>{m.clasificacion?.nivel ?? 'Sin clasificación'}</td>
        </tr>)}</tbody>
      </table></div>
    </>)}
  </main>
}
