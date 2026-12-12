import 'server-only'

import { createServerClient, type CookieMethodsServer } from '@supabase/ssr'
import { secureOrigin } from './environment'

export const supabaseSessionCookie = 'vibely-admin-auth'
export const cacheControl = 'private, no-store, max-age=0, must-revalidate'
export const sessionCookieOptions = {
  httpOnly: true,
  secure: process.env.NODE_ENV === 'production',
  sameSite: 'strict',
  path: '/',
} as const

export function isSupabaseSessionCookie(name: string) {
  if (name === supabaseSessionCookie) return true
  const prefix = supabaseSessionCookie + '.'
  return name.startsWith(prefix) && /^[0-9]+$/.test(name.slice(prefix.length))
}

export function createSupabase(cookies: CookieMethodsServer) {
  const url = process.env.SUPABASE_URL
  const key = process.env.SUPABASE_PUBLISHABLE_KEY
  if (!url || !key) throw new Error('Configuration Supabase absente.')

  return createServerClient(secureOrigin(url), key, {
    cookies,
    cookieOptions: { name: supabaseSessionCookie, ...sessionCookieOptions },
    global: {
      fetch: (input, init) => fetch(input, {
        ...init,
        cache: 'no-store',
        redirect: 'error',
        signal: AbortSignal.any([AbortSignal.timeout(15000), ...(init?.signal ? [init.signal] : [])]),
      }),
    },
  })
}
