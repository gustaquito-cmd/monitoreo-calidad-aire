import { useEffect, useMemo, useRef, useState } from 'react'
import * as THREE from 'three'
import { OrbitControls } from 'three/examples/jsm/controls/OrbitControls.js'
import { api } from './api'
import { muestrearDem } from './dem'

function VisorTerreno({ dem, estaciones, exageracion, onSeleccion, onError, resetRef }) {
  const contenedor = useRef(null)

  useEffect(() => {
    const elemento = contenedor.current
    let renderer
    let controls
    let observer
    let frame
    let pointerDown
    const recursos = []
    let quitarEventos = () => {}
    let liberado = false
    const liberar = () => {
      if (liberado) return
      liberado = true
      cancelAnimationFrame(frame)
      observer?.disconnect()
      quitarEventos()
      controls?.dispose()
      recursos.forEach((recurso) => recurso.dispose())
      if (renderer) {
        renderer.dispose()
        renderer.domElement.remove()
      }
      resetRef.current = null
    }
    try {
      const { west, south, east, north } = dem.bbox
      const anchoMetros = (east - west) * 111320 * Math.cos((north + south) * Math.PI / 360)
      const altoMetros = (north - south) * 111320
      const escala = 1000 / Math.max(anchoMetros, altoMetros)
      const ancho = anchoMetros * escala
      const alto = altoMetros * escala
      const altura = (elevacion) => (elevacion - dem.minElevation) * escala * exageracion
      if (![ancho, alto, escala, altura(dem.maxElevation)].every((n) => Number.isFinite(Math.fround(n))) || ancho <= 0 || alto <= 0) {
        throw new Error('Las dimensiones o elevaciones del DEM no permiten crear una escena 3D segura.')
      }

      const escena = new THREE.Scene()
      escena.background = new THREE.Color('#dce9ef')
      const camara = new THREE.PerspectiveCamera(45, 1, 0.1, 10000000)
      renderer = new THREE.WebGLRenderer({ antialias: true })
      renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2))
      renderer.domElement.setAttribute('aria-label', 'Superficie 3D de elevación y estaciones')
      renderer.domElement.setAttribute('role', 'img')
      elemento.appendChild(renderer.domElement)
      controls = new OrbitControls(camara, renderer.domElement)
      controls.enableDamping = true
      controls.enablePan = true

      const vertices = new Float32Array(dem.renderWidth * dem.renderHeight * 3)
      const colores = new Float32Array(vertices.length)
      const color = new THREE.Color()
      const rango = dem.maxElevation - dem.minElevation
      if (!Number.isFinite(rango)) throw new Error('El rango de elevación es demasiado grande.')
      for (let y = 0; y < dem.renderHeight; y++) {
        for (let x = 0; x < dem.renderWidth; x++) {
          const i = y * dem.renderWidth + x
          vertices[i * 3] = (x / (dem.renderWidth - 1) - 0.5) * ancho
          vertices[i * 3 + 1] = dem.valid[i] ? altura(dem.elevations[i]) : 0
          vertices[i * 3 + 2] = (y / (dem.renderHeight - 1) - 0.5) * alto
          const proporcion = rango === 0 || !dem.valid[i] ? 0.5 : (dem.elevations[i] - dem.minElevation) / rango
          color.setHSL(0.34 - 0.25 * proporcion, 0.42, 0.34 + 0.34 * proporcion)
          colores.set([color.r, color.g, color.b], i * 3)
        }
      }
      const indices = []
      for (let y = 0; y < dem.renderHeight - 1; y++) {
        for (let x = 0; x < dem.renderWidth - 1; x++) {
          const a = y * dem.renderWidth + x, b = a + 1, c = a + dem.renderWidth, d = c + 1
          if (dem.valid[a] && dem.valid[d] && dem.valid[b]) indices.push(a, d, b)
          if (dem.valid[a] && dem.valid[c] && dem.valid[d]) indices.push(a, c, d)
        }
      }
      if (!indices.length) throw new Error('El DEM no contiene celdas válidas contiguas para dibujar una superficie.')
      const geometria = new THREE.BufferGeometry()
      recursos.push(geometria)
      geometria.setAttribute('position', new THREE.BufferAttribute(vertices, 3))
      geometria.setAttribute('color', new THREE.BufferAttribute(colores, 3))
      geometria.setIndex(indices)
      geometria.computeVertexNormals()
      const material = new THREE.MeshStandardMaterial({ vertexColors: true, side: THREE.DoubleSide, roughness: 0.85 })
      recursos.push(material)
      escena.add(new THREE.Mesh(geometria, material))
      escena.add(new THREE.HemisphereLight(0xffffff, 0x536451, 2))
      const luz = new THREE.DirectionalLight(0xffffff, 2)
      luz.position.set(-500, 1000, -600)
      escena.add(luz)

      const marcadores = []
      const marcadorGeometria = new THREE.SphereGeometry(12, 12, 8)
      const marcadorMaterial = new THREE.MeshStandardMaterial({ color: '#b02020' })
      recursos.push(marcadorGeometria, marcadorMaterial)
      for (const estacion of estaciones) {
        const superficie = muestrearDem(dem, estacion.latitud, estacion.longitud)
        const elevacion = Number.isFinite(estacion.elevacion) ? estacion.elevacion : superficie
        if (elevacion === null) continue
        const marcador = new THREE.Mesh(marcadorGeometria, marcadorMaterial)
        const y = Math.max(altura(elevacion), superficie === null ? -Infinity : altura(superficie)) + 15
        if (!Number.isFinite(Math.fround(y))) throw new Error('La elevación de una estación excede el rango seguro de la escena.')
        marcador.position.set(((estacion.longitud - west) / (east - west) - 0.5) * ancho,
          y, ((north - estacion.latitud) / (north - south) - 0.5) * alto)
        marcador.userData.estacion = { ...estacion, elevacionMostrada: elevacion }
        marcadores.push(marcador)
        escena.add(marcador)
      }

      const centroY = altura(dem.maxElevation) / 2
      const reset = () => {
        controls.enableDamping = false
        controls.update()
        const aspecto = elemento.clientWidth / elemento.clientHeight || 1
        const distancia = Math.max(ancho, alto, altura(dem.maxElevation), 100) * 0.85 * Math.max(1, 1 / aspecto)
        controls.target.set(0, centroY, 0)
        camara.position.set(distancia, centroY + distancia, distancia)
        camara.near = Math.max(distancia / 10000, 0.01)
        camara.far = distancia * 100
        camara.updateProjectionMatrix()
        controls.update()
        controls.enableDamping = true
      }
      resetRef.current = reset
      reset()
      const resize = () => {
        const width = elemento.clientWidth, height = elemento.clientHeight
        if (!width || !height) return
        renderer.setSize(width, height)
        camara.aspect = width / height
        camara.updateProjectionMatrix()
      }
      observer = new ResizeObserver(resize)
      observer.observe(elemento)
      resize()
      const raycaster = new THREE.Raycaster()
      const puntero = new THREE.Vector2()
      const down = (evento) => { pointerDown = [evento.clientX, evento.clientY] }
      const up = (evento) => {
        if (!pointerDown || Math.hypot(evento.clientX - pointerDown[0], evento.clientY - pointerDown[1]) > 5) return
        const rect = renderer.domElement.getBoundingClientRect()
        puntero.set((evento.clientX - rect.left) / rect.width * 2 - 1, -(evento.clientY - rect.top) / rect.height * 2 + 1)
        raycaster.setFromCamera(puntero, camara)
        const objeto = raycaster.intersectObjects(marcadores)[0]?.object
        onSeleccion(objeto?.userData.estacion ?? null)
      }
      renderer.domElement.addEventListener('pointerdown', down)
      renderer.domElement.addEventListener('pointerup', up)
      quitarEventos = () => {
        renderer.domElement.removeEventListener('pointerdown', down)
        renderer.domElement.removeEventListener('pointerup', up)
      }
      const animar = () => {
        controls.update()
        renderer.render(escena, camara)
        frame = requestAnimationFrame(animar)
      }
      animar()
    } catch (error) {
      liberar()
      onError(error instanceof Error ? error.message : 'No se pudo crear el visor 3D.')
    }
    return liberar
  }, [dem, estaciones, exageracion, onSeleccion, onError, resetRef])

  return <div ref={contenedor} className="terreno-canvas" />
}

export default function Terreno3D() {
  const [dem, setDem] = useState(null)
  const [archivo, setArchivo] = useState('')
  const [estaciones, setEstaciones] = useState([])
  const [errorEstaciones, setErrorEstaciones] = useState('')
  const [error, setError] = useState('')
  const [cargando, setCargando] = useState(false)
  const [exageracion, setExageracion] = useState(2)
  const [seleccion, setSeleccion] = useState(null)
  const workerRef = useRef(null)
  const resetRef = useRef(null)
  const archivoRef = useRef(null)
  const visibles = useMemo(() => {
    if (!dem) return []
    const { west, south, east, north } = dem.bbox
    return estaciones.filter((e) => Number.isFinite(e.latitud) && Number.isFinite(e.longitud) &&
      e.latitud >= south && e.latitud <= north && e.longitud >= west && e.longitud <= east &&
      (Number.isFinite(e.elevacion) || muestrearDem(dem, e.latitud, e.longitud) !== null))
  }, [dem, estaciones])

  useEffect(() => {
    const abort = new AbortController()
    api('/api/estaciones', { signal: abort.signal }).then(setEstaciones).catch((e) => {
      if (e.name !== 'AbortError') setErrorEstaciones(e.status === 401
        ? 'La sesión ya no es válida. Vuelve a iniciar sesión.' : 'No se pudieron cargar las estaciones.')
    })
    return () => abort.abort()
  }, [])
  useEffect(() => () => workerRef.current?.terminate(), [])

  function limpiar(limpiarSelector = true) {
    workerRef.current?.terminate()
    workerRef.current = null
    setDem(null)
    setArchivo('')
    setError('')
    setSeleccion(null)
    setCargando(false)
    if (limpiarSelector && archivoRef.current) archivoRef.current.value = ''
  }

  function cargar(evento) {
    const nuevo = evento.target.files[0]
    if (!nuevo) return
    limpiar(false)
    setArchivo(nuevo.name)
    setCargando(true)
    const worker = new Worker(new URL('./demWorker.js', import.meta.url), { type: 'module' })
    workerRef.current = worker
    worker.onmessage = ({ data }) => {
      if (workerRef.current !== worker) return
      if (data.error) setError(data.error)
      else setDem(data.dem)
      setCargando(false)
      worker.terminate()
      workerRef.current = null
    }
    worker.onerror = () => {
      if (workerRef.current !== worker) return
      setError('No se pudo procesar el DEM. Comprueba el archivo e inténtalo de nuevo.')
      setCargando(false)
      worker.terminate()
      workerRef.current = null
    }
    worker.postMessage(nuevo)
  }

  return <main className="terreno-seccion">
    <h2>Terreno 3D</h2>
    <p>Carga un DEM GeoTIFF (.tif/.tiff) o ESRI ASCII Grid (.asc). El archivo se procesa solo en tu navegador.</p>
    <label>Archivo DEM <input ref={archivoRef} type="file" accept=".asc,.tif,.tiff" onChange={cargar} /></label>{' '}
    <button type="button" onClick={() => limpiar()}>Limpiar DEM</button>
    {archivo && <p>Archivo: {archivo}</p>}
    {cargando && <p role="status">Procesando DEM…</p>}
    {error && <p className="falla" role="alert">{error}</p>}
    {errorEstaciones && <p className="falla" role="alert">{errorEstaciones}</p>}
    {dem && <>
      <p>Formato: {dem.sourceFormat} · CRS: {dem.crs} · Dimensiones originales: {dem.width} × {dem.height} ·
        Renderizadas: {dem.renderWidth} × {dem.renderHeight} ({dem.renderWidth * dem.renderHeight} vértices)</p>
      <p>Extensión: oeste {dem.bbox.west}, sur {dem.bbox.south}, este {dem.bbox.east}, norte {dem.bbox.north}</p>
      <p>Elevación (m, unidad asumida): mínimo {dem.minElevation} <span className="terreno-leyenda" aria-hidden="true" /> máximo {dem.maxElevation}.
        Los colores representan elevación, no contaminación.</p>
      <label>Exageración vertical{' '}
        <select value={exageracion} onChange={(e) => { setExageracion(Number(e.target.value)); setSeleccion(null) }}>
          {[0.5, 1, 2, 3, 5].map((n) => <option key={n} value={n}>{n}x</option>)}
        </select>
      </label>{' '}
      <button type="button" onClick={() => resetRef.current?.()}>Restablecer cámara</button>
      <p>Estaciones visibles: {visibles.length}. Arrastra para rotar, usa la rueda para zoom y el botón derecho para desplazar.</p>
      <VisorTerreno dem={dem} estaciones={visibles} exageracion={exageracion} onSeleccion={setSeleccion} onError={setError} resetRef={resetRef} />
      {visibles.length > 0 && <div aria-label="Seleccionar estación">
        {visibles.map((estacion) => <button type="button" key={estacion.id} onClick={() => setSeleccion({
          ...estacion, elevacionMostrada: Number.isFinite(estacion.elevacion)
            ? estacion.elevacion : muestrearDem(dem, estacion.latitud, estacion.longitud)
        })}>{estacion.nombre} ({estacion.codigo})</button>)}
      </div>}
      {seleccion && <section aria-label="Estación seleccionada">
        <h3>{seleccion.nombre} ({seleccion.codigo})</h3>
        <p>Latitud: {seleccion.latitud} · Longitud: {seleccion.longitud} · Elevación: {seleccion.elevacionMostrada} m</p>
      </section>}
    </>}
  </main>
}
