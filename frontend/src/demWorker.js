import { MAX_ARCHIVO, parseAsc, parseGeoTiff, reducirDem } from './dem'

self.onmessage = async ({ data: archivo }) => {
  try {
    if (!archivo.size) throw new Error('El archivo está vacío.')
    if (archivo.size > MAX_ARCHIVO) throw new Error('El archivo supera el límite de 50 MiB.')
    const extension = archivo.name.toLowerCase().split('.').pop()
    if (!['asc', 'tif', 'tiff'].includes(extension) || !archivo.name.includes('.')) {
      throw new Error('Extensión no válida. Usa .asc, .tif o .tiff.')
    }
    const fuente = extension === 'asc' ? parseAsc(await archivo.text()) : await parseGeoTiff(await archivo.arrayBuffer())
    const dem = reducirDem(fuente)
    self.postMessage({ dem }, [dem.elevations.buffer, dem.valid.buffer])
  } catch (error) {
    self.postMessage({ error: error instanceof Error ? error.message : 'No se pudo leer el DEM.' })
  }
}
