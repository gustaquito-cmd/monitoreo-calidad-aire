import { useEffect, useState } from 'react'
import { MapContainer, TileLayer } from 'react-leaflet'

export default function App() {
  const [estado, setEstado] = useState(null)
  const [error, setError] = useState(false)

  useEffect(() => {
    fetch('/api/health')
      .then((r) => r.json())
      .then(setEstado)
      .catch(() => setError(true))
  }, [])

  const conectado = estado?.status === 'UP' && estado?.database === 'UP'

  return (
    <div className="layout">
      <header className="barra">
        <h1>Monitoreo de calidad del aire</h1>
        <p className={`estado ${conectado ? 'ok' : 'falla'}`}>
          {error
            ? 'Sin conexión con el servidor'
            : !estado
              ? 'Conectando…'
              : conectado
                ? `Servidor y base de datos activos · PostGIS ${estado.postgis}`
                : 'El servidor responde, pero la base de datos no'}
        </p>
      </header>
      <MapContainer center={[19.43, -99.13]} zoom={6} className="mapa">
        <TileLayer
          attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>'
          url="https://tile.openstreetmap.org/{z}/{x}/{y}.png"
        />
      </MapContainer>
    </div>
  )
}
