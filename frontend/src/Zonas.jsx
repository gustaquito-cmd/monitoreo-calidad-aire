import { useEffect, useState } from 'react'
import L from 'leaflet'
import 'leaflet-draw/dist/leaflet.draw.css'
import { MapContainer, Polygon, Popup, TileLayer, useMap } from 'react-leaflet'
import { api } from './api'

const posiciones = (g) => g.coordinates.map((ring) => ring.map(([lon, lat]) => [lat, lon]))

function VistaZona({ geometria }) {
  const mapa = useMap()
  useEffect(() => {
    if (geometria) mapa.fitBounds(L.latLngBounds(posiciones(geometria)[0]), { padding: [25, 25], maxZoom: 15 })
  }, [mapa, geometria])
  return null
}

function Dibujar({ inicial, onCambio, onError }) {
  const mapa = useMap()
  useEffect(() => {
    let active = true
    let cleanup = () => {}
    window.L = L
    import('leaflet-draw').then(() => {
      if (!active) return
      const capas = new L.FeatureGroup().addTo(mapa)
      if (inicial) L.geoJSON(inicial).eachLayer((layer) => capas.addLayer(layer))
      const control = new L.Control.Draw({
        draw: { polygon: { allowIntersection: false }, polyline: false, rectangle: false, circle: false, marker: false, circlemarker: false },
        edit: { featureGroup: capas }
      })
      mapa.addControl(control)
      function actualizar() {
        const layers = capas.getLayers()
        onCambio(layers.length ? layers[0].toGeoJSON().geometry : null)
      }
      function creado(event) { capas.clearLayers(); capas.addLayer(event.layer); actualizar() }
      mapa.on(L.Draw.Event.CREATED, creado)
      mapa.on(L.Draw.Event.EDITED, actualizar)
      mapa.on(L.Draw.Event.DELETED, actualizar)
      cleanup = () => {
        mapa.off(L.Draw.Event.CREATED, creado)
        mapa.off(L.Draw.Event.EDITED, actualizar)
        mapa.off(L.Draw.Event.DELETED, actualizar)
        mapa.removeControl(control)
        mapa.removeLayer(capas)
      }
    }).catch(() => { if (active) onError('No se pudo cargar el editor de polígonos.') })
    return () => { active = false; cleanup() }
  }, [mapa, inicial, onCambio, onError])
  return null
}

export default function Zonas({ rol }) {
  const [zonas, setZonas] = useState([])
  const [seleccion, setSeleccion] = useState(null)
  const [asociadas, setAsociadas] = useState([])
  const [dentro, setDentro] = useState([])
  const [form, setForm] = useState(null)
  const [geometria, setGeometria] = useState(null)
  const [inicial, setInicial] = useState(null)
  const [error, setError] = useState('')
  const [cargando, setCargando] = useState(true)
  const [guardando, setGuardando] = useState(false)
  const puedeEditar = rol === 'ADMIN' || rol === 'TECNICO'

  async function cargar() {
    setCargando(true)
    try { setZonas(await api('/api/zonas')); setError('') }
    catch { setError('No se pudieron cargar las zonas.') }
    finally { setCargando(false) }
  }
  useEffect(() => { cargar() }, [])
  useEffect(() => {
    if (seleccion == null) { setAsociadas([]); setDentro([]); return }
    const abort = new AbortController()
    Promise.all([
      api(`/api/zonas/${seleccion}/estaciones`, { signal: abort.signal }),
      api(`/api/zonas/${seleccion}/estaciones-dentro`, { signal: abort.signal })
    ]).then(([a, d]) => { setAsociadas(a); setDentro(d) }).catch((e) => {
      if (e.name !== 'AbortError') setError('No se pudieron cargar las estaciones de la zona.')
    })
    return () => abort.abort()
  }, [seleccion, zonas])
  const zona = zonas.find((z) => z.id === seleccion)

  function iniciar(z) {
    setForm({ id: z?.id ?? null, nombre: z?.nombre ?? '', descripcion: z?.descripcion ?? '' })
    setInicial(z?.geometria ?? null)
    setGeometria(z?.geometria ?? null)
    setError('')
  }

  async function guardar(e) {
    e.preventDefault()
    if (!geometria) { setError('Dibuja un polígono antes de guardar.'); return }
    setGuardando(true)
    try {
      const resultado = await api(form.id == null ? '/api/zonas' : `/api/zonas/${form.id}`, {
        method: form.id == null ? 'POST' : 'PUT',
        body: JSON.stringify({ nombre: form.nombre, descripcion: form.descripcion || null, geometria })
      })
      setForm(null)
      setSeleccion(resultado.id)
      await cargar()
    } catch (e) {
      setError(e.status === 400 ? 'Revisa el nombre y la geometría del polígono.' : 'No se pudo guardar la zona.')
    } finally { setGuardando(false) }
  }

  async function eliminar() {
    if (!window.confirm('¿Eliminar esta zona?')) return
    setGuardando(true)
    try { await api(`/api/zonas/${seleccion}`, { method: 'DELETE' }); setSeleccion(null); await cargar() }
    catch (e) { setError(e.status === 409 ? 'La zona tiene estaciones o capas de terreno asociadas.' : 'No se pudo eliminar la zona.') }
    finally { setGuardando(false) }
  }

  return <main className="estaciones">
    <h2>Zonas de estudio</h2>
    <p>Los polígonos representan áreas de estudio, no niveles de contaminación.</p>
    {error && <p className="falla" role="alert">{error}</p>}
    {cargando ? <p>Cargando zonas…</p> : zonas.length === 0 ? <p>No hay zonas registradas.</p> :
      <div className="zonas-lista">{zonas.map((z) =>
        <button type="button" key={z.id} onClick={() => { setSeleccion(z.id); setForm(null); setError('') }}>
          {z.nombre} ({z.cantidadEstaciones} estaciones asociadas)
        </button>)}</div>}
    {puedeEditar && <p><button type="button" onClick={() => iniciar(null)}>Nueva zona</button>{' '}
      {zona && <button type="button" onClick={() => iniciar(zona)}>Editar zona</button>}{' '}
      {zona && rol === 'ADMIN' && <button type="button" disabled={guardando} onClick={eliminar}>Eliminar zona</button>}</p>}
    {form && <form className="estacion-form" onSubmit={guardar}>
      <h3>{form.id == null ? 'Nueva zona' : 'Editar zona'}</h3>
      <label>Nombre <input required maxLength={150} value={form.nombre} onChange={(e) => setForm({ ...form, nombre: e.target.value })} /></label>
      <label>Descripción <textarea value={form.descripcion} onChange={(e) => setForm({ ...form, descripcion: e.target.value })} /></label>
      <p>Usa la herramienta de polígono del mapa; cierra el dibujo haciendo clic en el primer punto. Para editar, usa el lápiz y guarda los cambios del dibujo.</p>
      <div><button disabled={guardando} type="submit">Guardar zona</button>{' '}
        <button type="button" onClick={() => setForm(null)}>Cancelar</button></div>
    </form>}
    <MapContainer center={[19.43, -99.13]} zoom={6} zoomAnimation={false} className="zonas-mapa">
      <TileLayer attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>' url="https://tile.openstreetmap.org/{z}/{x}/{y}.png" />
      <VistaZona geometria={form ? inicial : zona?.geometria} />
      {form ? <Dibujar inicial={inicial} onCambio={setGeometria} onError={setError} /> :
        zona && <Polygon positions={posiciones(zona.geometria)} pathOptions={{ color: '#555', fillColor: '#999', fillOpacity: 0.15 }}>
          <Popup>{zona.nombre}</Popup>
        </Polygon>}
    </MapContainer>
    {zona && !form && <section>
      <h3>{zona.nombre}</h3><p>{zona.descripcion || 'Sin descripción'}</p>
      <h4>Estaciones asociadas ({asociadas.length})</h4>
      {asociadas.length ? <ul>{asociadas.map((e) => <li key={e.id}>{e.nombre} ({e.codigo}){!dentro.some((d) => d.id === e.id) && ' — fuera del polígono'}</li>)}</ul> : <p>Sin estaciones asociadas.</p>}
      <h4>Estaciones dentro o en el borde ({dentro.length})</h4>
      {dentro.length ? <ul>{dentro.map((e) => <li key={e.id}>{e.nombre} ({e.codigo}){!asociadas.some((a) => a.id === e.id) && ' — no asociada a esta zona'}</li>)}</ul> : <p>Sin estaciones dentro.</p>}
      <p>La asociación se administra desde Estaciones mediante el ID de zona: {zona.id}.</p>
    </section>}
  </main>
}
