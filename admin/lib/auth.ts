import 'server-only'

import type { SetAllCookies } from '@supabase/ssr'
import { cookies } from 'next/headers'
import { callBackend } from './backend'
import { isLegacyBackend } from './environment'
import { createSupabase, isSupabaseSessionCookie, sessionCookieOptions } from './supabase'

const legacyCookie = 'review_session'

export async function accessToken(writable = false) {
  const jar = await cookies()
  if (isLegacyBackend()) return jar.get(legacyCookie)?.value
  const stored = jar.getAll().filter(({ name }) => isSupabaseSessionCookie(name))
  if (stored.length === 0) return undefined

  const client = createSupabase({
    getAll: () => stored,
    setAll: (updates) => {
      if (writable) {
        for (const { name, value, options } of updates) jar.set(name, value, options)
      }
    },
  })
  // Forward the credential. Ktor verifies the JWT and the reviewer's role on every call.
  const { data } = await client.auth.getSession()
  return data.session?.access_token
}

async function assertReviewer(token: string) {
  const access = await callBackend('/verifications', token)
  if (access.status === 403) return 'Ce compte ne dispose pas des droits de vérification.'
  if (!access.ok) return 'Le service de vérification est indisponible.'
  return ''
}

export async function startSession(email: string, password: string) {
  const jar = await cookies()
  if (isLegacyBackend()) {
    const key = process.env.FIREBASE_WEB_API_KEY
    if (!key) throw new Error('Configuration Firebase absente.')
    const emulator = process.env.FIREBASE_AUTH_EMULATOR_HOST
    const host = emulator && /^(localhost|127\.0\.0\.1):\d+$/.test(emulator)
      ? 'http://' + emulator + '/identitytoolkit.googleapis.com'
      : 'https://identitytoolkit.googleapis.com'
    const response = await fetch(host + '/v1/accounts:signInWithPassword?key=' + encodeURIComponent(key), {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ email, password, returnSecureToken: true }),
      cache: 'no-store',
      redirect: 'error',
      signal: AbortSignal.timeout(15000),
    })
    if (response.status === 429) return 'Trop de tentatives. Réessayez dans quelques minutes.'
    if (response.status === 400 || response.status === 401) return 'Vérifiez votre adresse e-mail et votre mot de passe.'
    if (!response.ok) return 'Le service de connexion est indisponible. Réessayez.'
    const { idToken, expiresIn } = await response.json() as { idToken: string; expiresIn: string }
    const error = await assertReviewer(idToken)
    if (error) return error

    jar.set(legacyCookie, idToken, { ...sessionCookieOptions, maxAge: Math.min(Number(expiresIn), 3600) })
    return ''
  }

  const pending = new Map<string, Parameters<SetAllCookies>[0][number]>()
  const client = createSupabase({
    getAll: () => jar.getAll()
      .filter(({ name }) => isSupabaseSessionCookie(name))
      .map(({ name, value }) => ({ name, value: pending.get(name)?.value ?? value }))
      .concat([...pending.values()].filter(({ name }) => !jar.has(name))),
    setAll: (updates) => {
      for (const cookie of updates) pending.set(cookie.name, cookie)
    },
  })
  const { data, error } = await client.auth.signInWithPassword({ email, password })
  if (error?.status === 429) return 'Trop de tentatives. Réessayez dans quelques minutes.'
  if (error?.code === 'invalid_credentials' || error?.code === 'email_not_confirmed') {
    return 'Vérifiez votre adresse e-mail et votre mot de passe.'
  }
  if (!data.session) return 'Le service de connexion est indisponible. Réessayez.'

  let allowed = false
  try {
    const rejection = await assertReviewer(data.session.access_token)
    if (rejection) return rejection
    for (const { name, value, options } of pending.values()) jar.set(name, value, options)
    allowed = true
    return ''
  } finally {
    if (!allowed) await client.auth.signOut({ scope: 'local' }).catch(() => undefined)
  }
}

export async function endSession() {
  const jar = await cookies()
  const stored = jar.getAll().filter(({ name }) => isSupabaseSessionCookie(name))
  try {
    if (!isLegacyBackend() && stored.length > 0) {
      const client = createSupabase({
        getAll: () => stored,
        setAll: (updates) => {
          for (const { name, value, options } of updates) jar.set(name, value, options)
        },
      })
      await client.auth.signOut({ scope: 'local' })
    }
  } finally {
    for (const { name } of stored) jar.set(name, '', { ...sessionCookieOptions, maxAge: 0 })
    jar.set(legacyCookie, '', { ...sessionCookieOptions, maxAge: 0 })
  }
}
