import test from 'node:test'
import assert from 'node:assert/strict'
import { leyendasExportacion, metadataExportacion, nombreExportacion, textoSeguro } from '../src/exportacionInfo.js'

const datos = {
  metadata: { zonaNombre: 'Zona Centro', contaminanteCodigo: 'PM10', unidad: 'ug/m3',
    desde: '2025-01-01T00:00:00Z', hasta: '2025-01-02T00:00:00Z', modeloVariograma: 'ESFERICO' },
  umbrales: [{ nivel: 'Bajo', valorDesde: 0, valorHasta: 50, colorHex: '#00ff00' }],
  grid: [{ clasificacion: 'Sin clasificación' }]
}

test('nombre usa fecha local y extensiones admitidas', () => {
  const fecha = new Date(2026, 11, 7, 9, 4)
  assert.equal(nombreExportacion(fecha, 'png'), 'mapa-calidad-aire-20261207-0904.png')
  assert.equal(nombreExportacion(fecha, 'pdf'), 'mapa-calidad-aire-20261207-0904.pdf')
  assert.throws(() => nombreExportacion(fecha, 'exe'))
})

test('metadata solo describe interpolaciones realmente visibles y calculadas', () => {
  assert.deepEqual(metadataExportacion({ mostrarIdw: true, idw: null }), [])
  const lineas = metadataExportacion({ mostrarIdw: true, idw: datos, mostrarKriging: true, kriging: datos })
  assert.equal(lineas.length, 2)
  assert.match(lineas[0], /^IDW \| Zona: Zona Centro \| Contaminante: PM10/)
  assert.doesNotMatch(lineas[0], /Variograma/)
  assert.match(lineas[1], /Kriging .*Variograma: ESFERICO/)
  assert.deepEqual(metadataExportacion({ mostrarIdw: false, idw: datos }), [])
})

test('leyenda respeta capas visibles, umbrales y datos sin clasificación', () => {
  const lineas = leyendasExportacion({ mostrarEstaciones: true, mostrarIdw: true, idw: datos })
  assert.match(lineas[0].texto, /Estaciones/)
  assert.deepEqual(lineas[2], { color: '#00ff00', texto: 'Bajo: [0, 50)' })
  assert.deepEqual(lineas[3], { color: '#666666', texto: 'Sin clasificación' })
  assert.deepEqual(leyendasExportacion({ mostrarIdw: false, idw: datos }), [])
})

test('sanitiza controles y direccionalidad en texto de metadata', () => {
  assert.equal(textoSeguro('Zona\n\u202eCentro\t  A'), 'Zona Centro A')
})
