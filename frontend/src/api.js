const TOKEN_KEY = 'monitoreo-token'

export function getToken() {
  return sessionStorage.getItem(TOKEN_KEY)
}

export function setToken(token) {
  sessionStorage.setItem(TOKEN_KEY, token)
}

export function clearToken() {
  sessionStorage.removeItem(TOKEN_KEY)
}

async function apiResponse(path, options = {}) {
  const headers = new Headers(options.headers)
  const token = getToken()
  if (token) headers.set('Authorization', `Bearer ${token}`)
  if (options.body) headers.set('Content-Type', 'application/json')
  const response = await fetch(path, { ...options, headers })
  if (!response.ok) {
    const error = new Error(`Error HTTP ${response.status}`)
    error.status = response.status
    throw error
  }
  return response
}

export async function api(path, options = {}) {
  return (await apiResponse(path, options)).json()
}

export async function apiArchivo(path, options = {}) {
  const response = await apiResponse(path, options)
  return { blob: await response.blob(), disposition: response.headers.get('Content-Disposition') }
}
