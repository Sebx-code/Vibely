import { NextResponse, type NextRequest } from 'next/server'
import { isLegacyBackend } from './lib/environment'
import { cacheControl, createSupabase, isSupabaseSessionCookie } from './lib/supabase'

export async function proxy(request: NextRequest) {
  let response = NextResponse.next({ request })
  try {
    if (!isLegacyBackend() && request.cookies.getAll().some(({ name }) => isSupabaseSessionCookie(name))) {
      const client = createSupabase({
        getAll: () => request.cookies.getAll(),
        setAll: (updates, headers) => {
          for (const { name, value } of updates) request.cookies.set(name, value)
          const previousCookies = response.cookies.getAll()
          const previousHeaders = response.headers
          response = NextResponse.next({ request })
          for (const cookie of previousCookies) response.cookies.set(cookie)
          for (const { name, value, options } of updates) response.cookies.set(name, value, options)
          for (const name of ['Cache-Control', 'Pragma', 'Expires']) {
            const value = new Headers(headers).get(name) ?? previousHeaders.get(name)
            if (value) response.headers.set(name, value)
          }
        },
      })
      await client.auth.getClaims()
    }
  } catch {
    // The corresponding page, action or proof route reports service errors.
  }
  response.headers.set('Cache-Control', cacheControl)
  return response
}

export const config = { matcher: ['/', '/proofs/:path*'] }
