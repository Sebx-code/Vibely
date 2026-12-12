'use server'

import { cookies } from 'next/headers'
import { redirect } from 'next/navigation'
import { revalidatePath } from 'next/cache'
import { callBackend, sessionCookie } from './backend'

export async function login(previous, form) {
  const key = process.env.FIREBASE_WEB_API_KEY
  if (!key) return 'La connexion est momentanément indisponible.'
  const emulator = process.env.FIREBASE_AUTH_EMULATOR_HOST
  const host = emulator && /^(localhost|127\.0\.0\.1):\d+$/.test(emulator)
    ? 'http://' + emulator + '/identitytoolkit.googleapis.com'
    : 'https://identitytoolkit.googleapis.com'
  try {
    const response = await fetch(host + '/v1/accounts:signInWithPassword?key=' + encodeURIComponent(key), {
      method: 'POST', headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ email: form.get('email'), password: form.get('password'), returnSecureToken: true }),
      cache: 'no-store', redirect: 'error', signal: AbortSignal.timeout(15000)
    })
    if (!response.ok) return 'Connexion impossible. Vérifiez vos identifiants.'
    const { idToken, expiresIn } = await response.json()
    const access = await callBackend('', {}, idToken)
    if (access.status === 403) return 'Ce compte ne dispose pas des droits de vérification.'
    if (!access.ok) return 'Le service de vérification est indisponible.'
    const jar = await cookies()
    jar.set(sessionCookie, idToken, {
      httpOnly: true, secure: process.env.NODE_ENV === 'production', sameSite: 'strict',
      path: '/', maxAge: Math.min(Number(expiresIn), 3600)
    })
  } catch {
    return 'Le service de connexion est indisponible. Réessayez.'
  }
  redirect('/')
}

export async function logout() {
  const jar = await cookies()
  jar.delete(sessionCookie)
  redirect('/')
}

export async function decide(previous, form) {
  const uid = String(form.get('uid') ?? '')
  const submissionId = String(form.get('submissionId') ?? '')
  const choice = form.get('decision')
  const reason = String(form.get('reason') ?? '').trim()
  if (!['approve', 'reject'].includes(choice) || !uid || !submissionId) return 'Demande invalide.'
  if (choice === 'reject' && !reason) return 'Indiquez à l’étudiant ce qu’il doit corriger.'
  let result
  try {
    result = await callBackend('/' + encodeURIComponent(uid) + '/decision', {
      method: 'POST', headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ submissionId, approve: choice === 'approve', reason })
    })
  } catch { return 'Le serveur est indisponible. Actualisez la liste avant de réessayer.' }
  if (result.status === 401) return 'Session expirée. Reconnectez-vous.'
  if (result.status === 403) return 'Vous ne pouvez pas examiner cette demande.'
  if (result.status === 409) return 'Cette demande a changé. Actualisez la liste.'
  if (!result.ok) return 'La décision n’a pas pu être enregistrée.'
  revalidatePath('/')
  redirect(choice === 'approve' ? '/?decision=approved' : '/?decision=rejected')
}
