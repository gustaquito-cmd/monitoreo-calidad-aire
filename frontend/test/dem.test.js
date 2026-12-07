import test from 'node:test'
import assert from 'node:assert/strict'
import { writeArrayBuffer } from 'geotiff'
import { MAX_VERTICES, muestrearDem, parseAsc, parseGeoTiff, reducirDem } from '../src/dem.js'

const asc = (header, rows) => `${header}\n${rows}\n`
const header = 'ncols 3\nnrows 2\nxllcorner -100\nyllcorner 19\ncellsize 0.1\nNODATA_value -9999'

test('ASC corner interpreta filas desde el norte, NoData, bbox y extremos', () => {
  const dem = parseAsc(asc(header, '1 2 -9999\n4 5 6'))
  assert.deepEqual(dem.bbox, { west: -100, south: 19, east: -99.7, north: 19.2 })
  assert.deepEqual([...dem.valid], [1, 1, 0, 1, 1, 1])
  assert.deepEqual([dem.minElevation, dem.maxElevation], [1, 6])
})

test('ASC center convierte centro inferior izquierdo a esquina', () => {
  const dem = parseAsc(asc('NCOLS 2\nNROWS 2\nXLLCENTER 10.5\nYLLCENTER 20.5\nCELLSIZE 1', '1 2\n3 4'))
  assert.deepEqual(dem.bbox, { west: 10, south: 20, east: 12, north: 22 })
})

test('ASC rechaza filas, columnas, valores, georreferenciación y tamaño inválidos', () => {
  assert.throws(() => parseAsc(asc(header, '1 2 3')), /filas/)
  assert.throws(() => parseAsc(asc(header, '1 2\n3 4 5')), /columnas/)
  assert.throws(() => parseAsc(asc(header, '1 2 Infinity\n3 4 5')), /inválidas/)
  assert.throws(() => parseAsc(asc(header.replace('cellsize 0.1', 'cellsize 0'), '1 2 3\n4 5 6')), /resolución/)
  assert.throws(() => parseAsc(asc(header.replace('xllcorner -100', 'xllcorner -200'), '1 2 3\n4 5 6')), /extensión/)
  assert.throws(() => parseAsc(asc(header, '-9999 -9999 -9999\n-9999 -9999 -9999')), /únicamente/)
  assert.throws(() => parseAsc('ncols 10000\nnrows 2000\nxllcorner 0\nyllcorner 0\ncellsize 1\n'), /grande/)
})

test('reducción limita vértices, conserva extensión y aproxima extremos de un gradiente', () => {
  const width = 300, height = 300
  const elevations = Float64Array.from({ length: width * height }, (_, i) => Math.floor(i / width) + i % width)
  const original = { width, height, elevations, valid: new Uint8Array(width * height).fill(1),
    bbox: { west: 0, south: 0, east: 3, north: 3 }, minElevation: 0, maxElevation: 598 }
  const dem = reducirDem(original)
  assert.ok(dem.renderWidth * dem.renderHeight <= MAX_VERTICES)
  assert.deepEqual(dem.bbox, original.bbox)
  assert.ok(Math.abs(dem.elevations[0]) < 0.01)
  assert.ok(Math.abs(dem.elevations.at(-1) - 598) < 0.01)
})

test('reducción conserva extremos aislados cercanos a vértices válidos', () => {
  const width = 300, height = 300
  const elevations = new Float64Array(width * height).fill(10)
  elevations[21 * width + 21] = -20
  elevations[271 * width + 271] = 200
  const dem = reducirDem({ width, height, elevations, valid: new Uint8Array(width * height).fill(1),
    bbox: { west: 0, south: 0, east: 3, north: 3 }, minElevation: -20, maxElevation: 200 })
  assert.ok(dem.elevations.includes(-20))
  assert.ok(dem.elevations.includes(200))
})

test('muestreo interpola dentro, rechaza fuera y no inventa valores NoData', () => {
  const dem = reducirDem(parseAsc(asc('ncols 2\nnrows 2\nxllcorner 0\nyllcorner 0\ncellsize 1', '10 20\n30 40')))
  assert.equal(muestrearDem(dem, 1, 1), 25)
  assert.equal(muestrearDem(dem, 2, 0), 10)
  assert.equal(muestrearDem(dem, 2.1, 0), null)
  const conHueco = reducirDem(parseAsc(asc('ncols 2\nnrows 2\nxllcorner 0\nyllcorner 0\ncellsize 1\nNODATA_value -9999', '10 -9999\n30 40')))
  assert.equal(muestrearDem(conHueco, 1, 1), null)
})

test('GeoTIFF WGS84 lee datos y rechaza CRS diferente', async () => {
  const metadata = { width: 2, height: 2, GeographicTypeGeoKey: 4326, GTRasterTypeGeoKey: 1,
    ModelPixelScale: [1, 1, 0], ModelTiepoint: [0, 0, 0, 10, 22, 0] }
  const dem = await parseGeoTiff(await writeArrayBuffer([1, 2, 3, 4], metadata))
  assert.deepEqual(dem.bbox, { west: 10, south: 20, east: 12, north: 22 })
  assert.deepEqual([dem.minElevation, dem.maxElevation], [1, 4])
  const otro = await writeArrayBuffer([1, 2, 3, 4], { width: 2, height: 2, GeographicTypeGeoKey: 4269,
    ModelPixelScale: [1, 1, 0], ModelTiepoint: [0, 0, 0, 10, 22, 0] })
  await assert.rejects(() => parseGeoTiff(otro), /CRS/)
})

test('GeoTIFF PixelIsPoint ajusta la extensión alrededor de los centros', async () => {
  const buffer = await writeArrayBuffer([1, 2, 3, 4], { width: 2, height: 2,
    GeographicTypeGeoKey: 4326, GTRasterTypeGeoKey: 2,
    ModelPixelScale: [1, 1, 0], ModelTiepoint: [0, 0, 0, 10.5, 21.5, 0] })
  assert.deepEqual((await parseGeoTiff(buffer)).bbox, { west: 10, south: 20, east: 12, north: 22 })
})

test('GeoTIFF respeta NoData sin convertirlo en elevación', async () => {
  const buffer = await writeArrayBuffer([1, 2, 0, 4], { width: 2, height: 2,
    GeographicTypeGeoKey: 4326, GDAL_NODATA: '0',
    ModelPixelScale: [1, 1, 0], ModelTiepoint: [0, 0, 0, 10, 22, 0] })
  const dem = await parseGeoTiff(buffer)
  assert.deepEqual([...dem.valid], [1, 1, 0, 1])
  assert.deepEqual([dem.minElevation, dem.maxElevation], [1, 4])
})
