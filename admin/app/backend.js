import { cookies } from 'next/headers'

export const sessionCookie = 'review_session'
export async function callBackend(path, options = {}, token) {
  const credential = token ?? (await cookies()).get(sessionCookie)?.value
  if (!credential) return new Response(null, { status: 401 })
  const origin = new URL(process.env.KTOR_API_URL || 'http://127.0.0.1:8082')
  if (origin.protocol !== 'https:' && !(origin.protocol === 'http:' && ['localhost', '127.0.0.1'].includes(origin.hostname))) {
    throw new Error('HTTPS requis pour joindre le serveur distant.')
  }
  return fetch(new URL('/api/admin/verifications' + path, origin), {
    ...options,
    headers: { ...options.headers, Authorization: 'Bearer ' + credential },
    cache: 'no-store',
    redirect: 'error',
    signal: AbortSignal.timeout(15000)
  })
}
