export function textoSeguro(valor) {
  return String(valor ?? '').replace(/[\u0000-\u001f\u007f-\u009f\u202a-\u202e\u2066-\u2069]/g, ' ').replace(/\s+/g, ' ').trim()
}

export function nombreExportacion(fecha, formato) {
  if (!(fecha instanceof Date) || !Number.isFinite(fecha.getTime()) || !['png', 'pdf'].includes(formato)) {
    throw new Error('No se pudo generar el nombre de la exportación.')
  }
  const dos = (n) => String(n).padStart(2, '0')
  return `mapa-calidad-aire-${fecha.getFullYear()}${dos(fecha.getMonth() + 1)}${dos(fecha.getDate())}-${dos(fecha.getHours())}${dos(fecha.getMinutes())}.${formato}`
}

function fechaLocal(fecha) {
  const valor = new Date(fecha)
  if (!Number.isFinite(valor.getTime())) throw new Error('El periodo de interpolación no es válido.')
  return valor.toLocaleString('es-MX')
}

export function metadataExportacion({ mostrarIdw, idw, mostrarKriging, kriging }) {
  return [
    mostrarIdw && idw && ['IDW', idw],
    mostrarKriging && kriging && ['Kriging', kriging]
  ].filter(Boolean).map(([metodo, resultado]) => {
    const m = resultado.metadata
    const modelo = metodo === 'Kriging' ? ` | Variograma: ${textoSeguro(m.modeloVariograma)}` : ''
    return `${metodo} | Zona: ${textoSeguro(m.zonaNombre)} | Contaminante: ${textoSeguro(m.contaminanteCodigo)} (${textoSeguro(m.unidad)}) | Periodo: ${fechaLocal(m.desde)} - ${fechaLocal(m.hasta)}${modelo}`
  })
}

export function leyendasExportacion({ mostrarEstaciones, mostrarCalor, resultado, mostrarIdw, idw, mostrarKriging, kriging }) {
  const lineas = []
  if (mostrarEstaciones) {
    lineas.push({ texto: 'Estaciones: activa (azul) / inactiva (morado); colores por estado, no por riesgo.' })
  }
  if (mostrarCalor && resultado) lineas.push({ texto: 'Mediciones: colores de clasificación; gris indica sin clasificación.' })
  for (const [visible, datos, nombre] of [[mostrarIdw, idw, 'IDW'], [mostrarKriging, kriging, 'Kriging']]) {
    if (!visible || !datos) continue
    lineas.push({ texto: `Estimación ${nombre}: ${textoSeguro(datos.metadata.contaminanteCodigo)} (${textoSeguro(datos.metadata.unidad)})` })
    if (!datos.umbrales.length) lineas.push({ texto: 'Sin clasificación configurada' })
    for (const umbral of datos.umbrales) {
      lineas.push({ color: /^#[0-9a-f]{6}$/i.test(umbral.colorHex) ? umbral.colorHex : '#666666',
        texto: `${textoSeguro(umbral.nivel)}: [${umbral.valorDesde}, ${umbral.valorHasta ?? '∞'})` })
    }
    if (datos.grid.some((p) => p.clasificacion === 'Sin clasificación')) {
      lineas.push({ color: '#666666', texto: 'Sin clasificación' })
    }
  }
  return lineas
}
