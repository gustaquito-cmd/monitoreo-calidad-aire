import { useEffect, useState } from 'react'
import { api } from './api'

export default function FiltrosAnalisis({ onResultado }) {
  const [contaminantes, setContaminantes] = useState([])
  const [filtro, setFiltro] = useState({ contaminanteId: '', desde: '', hasta: '' })
  const [error, setError] = useState('')
  const [cargando, setCargando] = useState(false)

  function cambiarFiltro(campo, valor) {
    setFiltro((actual) => ({ ...actual, [campo]: valor }))
    onResultado(null)
  }

  useEffect(() => {
    const abort = new AbortController()
    api('/api/contaminantes', { signal: abort.signal }).then(setContaminantes).catch((e) => {
      if (e.name !== 'AbortError') setError('No se pudieron cargar los contaminantes.')
    })
    return () => abort.abort()
  }, [])

  async function consultar(event) {
    event.preventDefault()
    setError('')
    setCargando(true)
    onResultado(null)
    try {
      const params = new URLSearchParams({ contaminanteId: filtro.contaminanteId })
      if (filtro.desde) params.set('desde', new Date(filtro.desde).toISOString())
      if (filtro.hasta) params.set('hasta', new Date(filtro.hasta).toISOString())
      onResultado(await api(`/api/analisis/mediciones?${params}`))
    } catch (e) {
      setError(e.status === 400
        ? 'Revisa las fechas; si hay más de 5000 mediciones, restringe el rango.'
        : e.status === 401 ? 'La sesión ya no es válida. Vuelve a iniciar sesión.'
          : 'No se pudo consultar el análisis.')
    } finally {
      setCargando(false)
    }
  }

  return <form className="filtros-analisis" onSubmit={consultar}>
    <label>Contaminante <select required disabled={cargando} value={filtro.contaminanteId}
      onChange={(e) => cambiarFiltro('contaminanteId', e.target.value)}>
      <option value="">Selecciona un contaminante</option>
      {contaminantes.map((c) => <option key={c.id} value={c.id}>{c.codigo} ({c.unidad})</option>)}
    </select></label>
    <label>Desde <input type="datetime-local" disabled={cargando} value={filtro.desde}
      onChange={(e) => cambiarFiltro('desde', e.target.value)} /></label>
    <label>Hasta <input type="datetime-local" disabled={cargando} value={filtro.hasta}
      onChange={(e) => cambiarFiltro('hasta', e.target.value)} /></label>
    <button type="submit" disabled={cargando}>{cargando ? 'Consultando…' : 'Aplicar filtros'}</button>
    {error && <span className="falla" role="alert">{error}</span>}
  </form>
}
