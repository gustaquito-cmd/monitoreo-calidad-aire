import { leyendasExportacion, metadataExportacion, nombreExportacion } from './exportacionInfo'

const ATRIBUCION = '© OpenStreetMap contributors'

export class ErrorExportacion extends Error {}

function cargarTesela(url) {
  return new Promise((resolve, reject) => {
    const imagen = new Image()
    const terminar = (error) => {
      clearTimeout(timeout)
      imagen.onload = null
      imagen.onerror = null
      if (error) reject(new ErrorExportacion('No se pudieron capturar las teselas por CORS o conexión. Reintenta cuando el mapa esté cargado.'))
      else {
        try {
          const canvas = document.createElement('canvas')
          canvas.width = imagen.naturalWidth
          canvas.height = imagen.naturalHeight
          canvas.getContext('2d').drawImage(imagen, 0, 0)
          resolve(canvas.toDataURL('image/png'))
        } catch {
          reject(new ErrorExportacion('El proveedor del mapa no permite exportar sus teselas por CORS.'))
        }
      }
    }
    const timeout = setTimeout(() => terminar(true), 15000)
    imagen.crossOrigin = 'anonymous'
    imagen.onload = () => terminar(false)
    imagen.onerror = () => terminar(true)
    imagen.src = url
  })
}

async function teselasVisibles(elemento) {
  const limites = elemento.getBoundingClientRect()
  const tiles = [...elemento.querySelectorAll('img.leaflet-tile')].filter((tile) => {
    const rect = tile.getBoundingClientRect()
    return rect.right > limites.left && rect.left < limites.right &&
      rect.bottom > limites.top && rect.top < limites.bottom
  })
  if (!tiles.length || tiles.some((tile) => !tile.complete || !tile.naturalWidth)) {
    throw new ErrorExportacion('Las teselas del mapa aún no están disponibles. Espera a que carguen e inténtalo de nuevo.')
  }
  const urls = [...new Set(tiles.map((tile) => tile.currentSrc || tile.src))]
  const imagenes = await Promise.all(urls.map(cargarTesela))
  return new Map(urls.map((url, i) => [url, imagenes[i]]))
}

function envolver(contexto, texto, ancho) {
  const lineas = []
  let actual = ''
  for (const palabra of texto.split(' ')) {
    const candidato = actual ? `${actual} ${palabra}` : palabra
    if (contexto.measureText(candidato).width <= ancho) {
      actual = candidato
      continue
    }
    if (actual) lineas.push(actual)
    actual = ''
    for (const caracter of palabra) {
      if (actual && contexto.measureText(actual + caracter).width > ancho) {
        lineas.push(actual)
        actual = ''
      }
      actual += caracter
    }
  }
  if (actual) lineas.push(actual)
  return lineas.length ? lineas : ['']
}

function agregarInformacion(mapa, estado, escala) {
  const metadata = metadataExportacion(estado)
  const leyendas = leyendasExportacion(estado)
  const medir = document.createElement('canvas').getContext('2d')
  const margen = 14 * escala, alturaLinea = 21 * escala
  medir.font = `${14 * escala}px sans-serif`
  const lineas = []
  for (const texto of metadata) lineas.push(...envolver(medir, texto, mapa.width - margen * 2).map((linea) => ({ texto: linea })))
  for (const item of leyendas) {
    const partes = envolver(medir, item.texto, mapa.width - margen * 2 - 20 * escala)
    partes.forEach((texto, i) => lineas.push({ texto, color: i === 0 ? item.color : null, sangria: Boolean(item.color) }))
  }
  lineas.push(...envolver(medir, ATRIBUCION, mapa.width - margen * 2).map((texto) => ({ texto })))
  const altura = mapa.height + margen * 2 + lineas.length * alturaLinea
  if (altura > 16000 || mapa.width * altura > 16000000) {
    throw new ErrorExportacion('El mapa o su leyenda son demasiado grandes para exportarlos. Reduce el tamaño de la ventana.')
  }
  const resultado = document.createElement('canvas')
  resultado.width = mapa.width
  resultado.height = altura
  const contexto = resultado.getContext('2d')
  contexto.fillStyle = '#ffffff'
  contexto.fillRect(0, 0, resultado.width, resultado.height)
  contexto.drawImage(mapa, 0, 0)
  contexto.font = `${14 * escala}px sans-serif`
  contexto.textBaseline = 'middle'
  lineas.forEach((linea, i) => {
    const y = mapa.height + margen + (i + 0.5) * alturaLinea
    if (linea.color) {
      contexto.fillStyle = linea.color
      contexto.fillRect(margen, y - 6 * escala, 12 * escala, 12 * escala)
      contexto.strokeStyle = '#333333'
      contexto.strokeRect(margen, y - 6 * escala, 12 * escala, 12 * escala)
    }
    contexto.fillStyle = '#111111'
    contexto.fillText(linea.texto, margen + (linea.sangria ? 20 * escala : 0), y)
  })
  return resultado
}

function pngBlob(canvas) {
  return new Promise((resolve, reject) => {
    canvas.toBlob((blob) => blob ? resolve(blob) : reject(new ErrorExportacion('No se pudo generar la imagen PNG.')), 'image/png')
  })
}

function descargar(blob, nombre) {
  const url = URL.createObjectURL(blob)
  const enlace = document.createElement('a')
  enlace.href = url
  enlace.download = nombre
  document.body.appendChild(enlace)
  enlace.click()
  enlace.remove()
  setTimeout(() => URL.revokeObjectURL(url), 60000)
}

export async function exportarMapa(mapa, estado, formato, comprobarEstado) {
  const elemento = mapa.getContainer()
  const ancho = elemento.clientWidth, alto = elemento.clientHeight
  if (ancho < 100 || alto < 100) throw new ErrorExportacion('El mapa es demasiado pequeño para exportarlo.')
  const escala = Math.min(window.devicePixelRatio || 1, 2, Math.sqrt(8000000 / (ancho * alto)))
  if (escala < 0.25) throw new ErrorExportacion('El mapa es demasiado grande para exportarlo.')
  const teselas = await teselasVisibles(elemento)
  comprobarEstado()
  const { default: html2canvas } = await import('html2canvas')
  const captura = await html2canvas(elemento, {
    scale: escala, useCORS: true, logging: false, backgroundColor: '#ffffff',
    ignoreElements: (el) => el.classList?.contains('leaflet-control-zoom'),
    onclone: async (_documento, copia) => {
      const cargando = []
      for (const tile of copia.querySelectorAll('img.leaflet-tile')) {
        const datos = teselas.get(tile.currentSrc || tile.src)
        if (!datos) continue
        tile.removeAttribute('srcset')
        tile.src = datos
        cargando.push(tile.decode())
      }
      await Promise.all(cargando)
    }
  })
  comprobarEstado()
  const imagen = agregarInformacion(captura, estado, escala)
  const fecha = new Date()
  let blob
  if (formato === 'png') {
    blob = await pngBlob(imagen)
  } else {
    const { jsPDF } = await import('jspdf')
    const pdf = new jsPDF({ orientation: 'landscape', unit: 'mm', format: 'a4' })
    const anchoPagina = pdf.internal.pageSize.getWidth(), altoPagina = pdf.internal.pageSize.getHeight()
    pdf.setFontSize(16)
    pdf.text('Mapa de Calidad del Aire', 10, 12)
    pdf.setFontSize(10)
    pdf.text(`Generado: ${fecha.toLocaleString('es-MX')}`, 10, 19)
    const factor = Math.min((anchoPagina - 20) / imagen.width, (altoPagina - 30) / imagen.height)
    pdf.addImage(imagen, 'PNG', 10, 23, imagen.width * factor, imagen.height * factor)
    blob = pdf.output('blob')
  }
  comprobarEstado()
  descargar(blob, nombreExportacion(fecha, formato))
}
