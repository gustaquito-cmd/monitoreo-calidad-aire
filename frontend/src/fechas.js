export function fechaLocal(utc) {
  const fecha = new Date(utc)
  const local = new Date(fecha.getTime() - fecha.getTimezoneOffset() * 60000)
  return local.toISOString().slice(0, 23)
}
