import { callBackend } from '../../../backend'
export async function GET(request, { params }) {
  const { uid, version } = await params
  const response = await callBackend('/' + encodeURIComponent(uid) + '/proof/' + encodeURIComponent(version))
  return new Response(response.ok ? response.body : null, {
    status: response.status,
    headers: { 'Content-Type': 'image/jpeg', 'Cache-Control': 'private, no-store', 'X-Content-Type-Options': 'nosniff', 'Cross-Origin-Resource-Policy': 'same-origin' }
  })
}
