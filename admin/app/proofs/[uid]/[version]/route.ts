import { accessToken } from '../../../../lib/auth'
import { callBackend, validIdentifier } from '../../../../lib/backend'
import { cacheControl } from '../../../../lib/supabase'

const headers = {
  'Content-Type': 'image/jpeg',
  'Cache-Control': cacheControl,
  'X-Content-Type-Options': 'nosniff',
  'Cross-Origin-Resource-Policy': 'same-origin',
}

export async function GET(_request: Request, { params }: { params: Promise<{ uid: string; version: string }> }) {
  const { uid, version } = await params
  if (!validIdentifier(uid) || !validIdentifier(version, 64)) {
    return new Response(null, { status: 400, headers })
  }
  try {
    const path = `/verifications/${encodeURIComponent(uid)}/proof/${encodeURIComponent(version)}` as const
    const response = await callBackend(path, await accessToken(true))
    return new Response(response.ok ? response.body : null, { status: response.status, headers })
  } catch {
    return new Response(null, { status: 503, headers })
  }
}
