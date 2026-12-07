import { useEffect, useRef, useState } from 'react'
import { ErrorExportacion, exportarMapa } from './capturarMapa'

export default function ExportarMapa({ mapaRef, estado }) {
  const [generando, setGenerando] = useState(false)
  const [error, setError] = useState('')
  const actual = useRef(estado)
  const ocupado = useRef(false)
  const montado = useRef(true)
  actual.current = estado

  useEffect(() => {
    montado.current = true
    return () => { montado.current = false }
  }, [])

  async function exportar(formato) {
    if (ocupado.current) return
    ocupado.current = true
    setGenerando(true)
    setError('')
    const mapa = mapaRef.current
    const inicial = actual.current
    let cambio = false
    const marcarCambio = () => { cambio = true }
    const comprobarEstado = () => {
      if (!montado.current || cambio || Object.keys(inicial).some((clave) => inicial[clave] !== actual.current[clave])) {
        throw new ErrorExportacion('El mapa o sus capas cambiaron durante la exportación. Inténtalo de nuevo.')
      }
    }
    try {
      if (!mapa) throw new ErrorExportacion('El mapa todavía no está disponible.')
      mapa.on('movestart zoomstart resize layeradd layerremove', marcarCambio)
      await exportarMapa(mapa, inicial, formato, comprobarEstado)
    } catch (e) {
      if (montado.current) setError(e instanceof ErrorExportacion ? e.message : 'No se pudo exportar el mapa. Comprueba la conexión e inténtalo de nuevo.')
    } finally {
      mapa?.off('movestart zoomstart resize layeradd layerremove', marcarCambio)
      ocupado.current = false
      if (montado.current) setGenerando(false)
    }
  }

  return <div className="mapa-exportacion">
    <strong>Exportar mapa</strong>{' '}
    <button type="button" disabled={generando} onClick={() => exportar('png')}>Exportar PNG</button>{' '}
    <button type="button" disabled={generando} onClick={() => exportar('pdf')}>Exportar PDF</button>{' '}
    {generando && <span className="mapa-exportacion-mensaje" role="status">Generando exportación…</span>}
    {error && <span className="mapa-exportacion-mensaje falla" role="alert">{error}</span>}
  </div>
}
