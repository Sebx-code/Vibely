import 'server-only'

import { secureOrigin } from './environment'

export function callBackend(path: `/${string}`, credential?: string, options: RequestInit = {}) {
  if (!credential) return Promise.resolve(new Response(null, { status: 401 }))
  const origin = secureOrigin(process.env.KTOR_API_URL || 'http://127.0.0.1:8082')
  const headers = new Headers(options.headers)
  headers.set('Authorization', 'Bearer ' + credential)

  return fetch(new URL('/api/admin' + path, origin), {
    ...options,
    headers,
    cache: 'no-store',
    redirect: 'error',
    signal: AbortSignal.timeout(15000),
  })
}

export async function readBackend<T>(path: `/${string}`, credential: string) {
  try {
    const response = await callBackend(path, credential)
    if (!response.ok) return { status: response.status, data: null }
    return { status: response.status, data: await response.json() as T }
  } catch {
    return { status: 503, data: null }
  }
}

export function validIdentifier(value: string, limit = 128) {
  return value.trim().length > 0 && value.length <= limit && !value.includes('/') && value !== '.' && value !== '..'
}
