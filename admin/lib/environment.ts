import 'server-only'

export function isLegacyBackend() {
  const provider = process.env.ADMIN_AUTH_PROVIDER ?? 'supabase'
  if (provider === 'supabase' || provider === 'firebase') return provider === 'firebase'
  throw new Error('ADMIN_AUTH_PROVIDER invalide.')
}

export function secureOrigin(value: string) {
  const url = new URL(value)
  const localHttp = url.protocol === 'http:' && ['localhost', '127.0.0.1', '[::1]'].includes(url.hostname)
  if ((url.protocol !== 'https:' && !localHttp) || url.username || url.password) {
    throw new Error('HTTPS est requis hors de la machine locale.')
  }
  return url.origin
}
