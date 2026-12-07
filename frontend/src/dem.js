export const MAX_ARCHIVO = 50 * 1024 * 1024
export const MAX_PIXELES = 10000000
export const MAX_VERTICES = 40000

function dimensiones(width, height) {
  if (!Number.isSafeInteger(width) || !Number.isSafeInteger(height) || width < 2 || height < 2 ||
      width * height > MAX_PIXELES) {
    throw new Error('Dimensiones inválidas o raster excesivamente grande (máximo 10 millones de píxeles).')
  }
}

function validarBbox(bbox) {
  const { west, south, east, north } = bbox
  if (![west, south, east, north].every(Number.isFinite) || west < -180 || east > 180 ||
      south < -90 || north > 90 || west >= east || south >= north) {
    throw new Error('La extensión geográfica no es válida para WGS84.')
  }
}

export function parseAsc(texto) {
  const lineas = texto.replace(/^\uFEFF/, '').split(/\r\n|\n|\r/)
  const cabecera = {}
  const claves = new Set(['ncols', 'nrows', 'xllcorner', 'xllcenter', 'yllcorner', 'yllcenter', 'cellsize', 'nodata_value'])
  let fila = 0
  while (fila < lineas.length) {
    const linea = lineas[fila].trim()
    if (!linea) { fila++; continue }
    const partes = linea.split(/\s+/)
    const clave = partes[0].toLowerCase()
    if (!claves.has(clave)) break
    if (partes.length !== 2 || clave in cabecera || partes[1] === '' || !Number.isFinite(Number(partes[1]))) {
      throw new Error('Encabezado ASC inválido.')
    }
    cabecera[clave] = Number(partes[1])
    fila++
  }
  const { ncols: width, nrows: height, cellsize, nodata_value: noDataValue } = cabecera
  dimensiones(width, height)
  if (!Number.isFinite(cellsize) || cellsize <= 0 ||
      ('xllcorner' in cabecera) === ('xllcenter' in cabecera) ||
      ('yllcorner' in cabecera) === ('yllcenter' in cabecera)) {
    throw new Error('Encabezado ASC incompleto o resolución espacial inválida.')
  }
  const west = cabecera.xllcorner ?? cabecera.xllcenter - cellsize / 2
  const south = cabecera.yllcorner ?? cabecera.yllcenter - cellsize / 2
  const bbox = { west, south, east: west + width * cellsize, north: south + height * cellsize }
  validarBbox(bbox)
  const elevations = new Float64Array(width * height)
  const valid = new Uint8Array(width * height)
  let minElevation = Infinity
  let maxElevation = -Infinity
  for (let y = 0; y < height; y++) {
    if (fila >= lineas.length || !lineas[fila].trim()) throw new Error('Cantidad de filas ASC incorrecta.')
    const valores = lineas[fila++].trim().split(/\s+/)
    if (valores.length !== width) throw new Error('Cantidad de columnas ASC incorrecta.')
    for (let x = 0; x < width; x++) {
      const valor = Number(valores[x])
      if (!Number.isFinite(valor)) throw new Error('El ASC contiene elevaciones inválidas.')
      if (noDataValue !== undefined && valor === noDataValue) continue
      elevations[y * width + x] = valor
      valid[y * width + x] = 1
      minElevation = Math.min(minElevation, valor)
      maxElevation = Math.max(maxElevation, valor)
    }
  }
  if (lineas.slice(fila).some((linea) => linea.trim())) throw new Error('Cantidad de filas ASC incorrecta.')
  if (minElevation === Infinity) throw new Error('El DEM contiene únicamente valores NoData.')
  return { width, height, bbox, elevations, valid, noDataValue: noDataValue ?? null, minElevation, maxElevation, sourceFormat: 'ESRI ASCII Grid', crs: 'EPSG:4326 (asumido)' }
}

export async function parseGeoTiff(buffer) {
  const { fromArrayBuffer } = await import('geotiff')
  const tiff = await fromArrayBuffer(buffer)
  const image = await tiff.getImage()
  const width = image.getWidth()
  const height = image.getHeight()
  dimensiones(width, height)
  const keys = image.getGeoKeys()
  if (!keys || keys.GeographicTypeGeoKey !== 4326 || keys.ProjectedCSTypeGeoKey ||
      (keys.GTModelTypeGeoKey && keys.GTModelTypeGeoKey !== 2)) {
    throw new Error('CRS no compatible o no identificado: se requiere GeoTIFF EPSG:4326.')
  }
  const directory = image.getFileDirectory()
  if ((!directory.ModelPixelScale || !directory.ModelTiepoint) && !directory.ModelTransformation) {
    throw new Error('El GeoTIFF no tiene georreferenciación.')
  }
  const transformacion = directory.ModelTransformation
  if (transformacion && (transformacion[1] !== 0 || transformacion[4] !== 0)) {
    throw new Error('No se admiten GeoTIFF con rotación o inclinación.')
  }
  if ((transformacion && (transformacion[0] <= 0 || transformacion[5] >= 0)) ||
      (!transformacion && (directory.ModelTiepoint.length !== 6 || directory.ModelPixelScale[0] <= 0 || directory.ModelPixelScale[1] <= 0 ||
        directory.ModelTiepoint[0] !== 0 || directory.ModelTiepoint[1] !== 0))) {
    throw new Error('Orientación o georreferenciación GeoTIFF no compatible.')
  }
  let [west, south, east, north] = image.getBoundingBox()
  if (keys.GTRasterTypeGeoKey === 2) {
    const dx = (east - west) / width, dy = (north - south) / height
    west -= dx / 2
    east -= dx / 2
    south += dy / 2
    north += dy / 2
  } else if (keys.GTRasterTypeGeoKey && keys.GTRasterTypeGeoKey !== 1) {
    throw new Error('Tipo de raster GeoTIFF no compatible.')
  }
  const bbox = { west, south, east, north }
  validarBbox(bbox)
  const datos = await image.readRasters({ samples: [0] })
  const banda = datos[0]
  const noDataValue = image.getGDALNoData()
  const elevations = new Float64Array(width * height)
  const valid = new Uint8Array(width * height)
  let minElevation = Infinity
  let maxElevation = -Infinity
  for (let i = 0; i < elevations.length; i++) {
    const valor = banda[i]
    if (noDataValue !== null && (valor === noDataValue || (Number.isNaN(valor) && Number.isNaN(noDataValue)))) continue
    if (!Number.isFinite(valor)) throw new Error('El GeoTIFF contiene elevaciones inválidas.')
    elevations[i] = valor
    valid[i] = 1
    minElevation = Math.min(minElevation, valor)
    maxElevation = Math.max(maxElevation, valor)
  }
  if (minElevation === Infinity) throw new Error('El DEM contiene únicamente valores NoData.')
  return { width, height, bbox, elevations, valid, noDataValue, minElevation, maxElevation, sourceFormat: 'GeoTIFF', crs: 'EPSG:4326' }
}

function interpolar(elevations, valid, width, height, x, y) {
  x = Math.max(0, Math.min(width - 1, x))
  y = Math.max(0, Math.min(height - 1, y))
  const x0 = Math.floor(x), x1 = Math.min(width - 1, x0 + 1)
  const y0 = Math.floor(y), y1 = Math.min(height - 1, y0 + 1)
  const dx = x - x0, dy = y - y0
  const puntos = [[x0, y0, (1 - dx) * (1 - dy)], [x1, y0, dx * (1 - dy)], [x0, y1, (1 - dx) * dy], [x1, y1, dx * dy]]
  let valor = 0
  for (const [px, py, peso] of puntos) {
    if (peso === 0) continue
    const i = py * width + px
    if (!valid[i]) return null
    valor += elevations[i] * peso
  }
  return Number.isFinite(valor) ? valor : null
}

export function reducirDem(dem) {
  const escala = Math.min(1, Math.sqrt(MAX_VERTICES / (dem.width * dem.height)))
  let renderWidth = Math.max(2, Math.floor(dem.width * escala))
  let renderHeight = Math.max(2, Math.floor(dem.height * escala))
  while (renderWidth * renderHeight > MAX_VERTICES) {
    if (renderWidth > renderHeight) renderWidth--
    else renderHeight--
  }
  const elevations = new Float64Array(renderWidth * renderHeight)
  const valid = new Uint8Array(renderWidth * renderHeight)
  for (let y = 0; y < renderHeight; y++) {
    for (let x = 0; x < renderWidth; x++) {
      const valor = interpolar(dem.elevations, dem.valid, dem.width, dem.height,
        x / (renderWidth - 1) * dem.width - 0.5, y / (renderHeight - 1) * dem.height - 0.5)
      const i = y * renderWidth + x
      if (valor !== null) { elevations[i] = valor; valid[i] = 1 }
    }
  }
  if (renderWidth < dem.width || renderHeight < dem.height) {
    let minimo = -1, maximo = -1
    for (let i = 0; i < dem.elevations.length && (minimo < 0 || maximo < 0); i++) {
      if (!dem.valid[i]) continue
      if (minimo < 0 && dem.elevations[i] === dem.minElevation) minimo = i
      if (maximo < 0 && dem.elevations[i] === dem.maxElevation) maximo = i
    }
    const destino = (i) => {
      const x = Math.round(((i % dem.width) + 0.5) / dem.width * (renderWidth - 1))
      const y = Math.round((Math.floor(i / dem.width) + 0.5) / dem.height * (renderHeight - 1))
      return y * renderWidth + x
    }
    if (minimo >= 0 && maximo >= 0) {
      const destinoMin = destino(minimo), destinoMax = destino(maximo)
      if (valid[destinoMin]) elevations[destinoMin] = dem.minElevation
      if (valid[destinoMax] && destinoMax !== destinoMin) elevations[destinoMax] = dem.maxElevation
    }
  }
  if (!valid.some(Boolean)) throw new Error('La reducción no produjo elevaciones válidas para mostrar.')
  return { ...dem, renderWidth, renderHeight, elevations, valid }
}

export function muestrearDem(dem, latitud, longitud) {
  const { west, south, east, north } = dem.bbox
  if (!Number.isFinite(latitud) || !Number.isFinite(longitud) ||
      longitud < west || longitud > east || latitud < south || latitud > north) return null
  return interpolar(dem.elevations, dem.valid, dem.renderWidth, dem.renderHeight,
    (longitud - west) / (east - west) * (dem.renderWidth - 1),
    (north - latitud) / (north - south) * (dem.renderHeight - 1))
}
