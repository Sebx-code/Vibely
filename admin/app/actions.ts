'use server'

import { revalidatePath } from 'next/cache'
import { redirect } from 'next/navigation'
import { accessToken, endSession, startSession } from '../lib/auth'
import { callBackend, validIdentifier } from '../lib/backend'
import { isLegacyBackend } from '../lib/environment'

export async function login(_previous: string, form: FormData) {
  const email = form.get('email')
  const password = form.get('password')
  if (typeof email !== 'string' || typeof password !== 'string' || !email.trim() || !password ||
      email.length > 254 || password.length > 4096) {
    return 'Renseignez votre adresse e-mail et votre mot de passe.'
  }
  try {
    const error = await startSession(email.trim(), password)
    if (error) return error
  } catch {
    return 'Le service de connexion est indisponible. Réessayez.'
  }
  redirect('/')
}

export async function logout() {
  await endSession().catch(() => undefined)
  revalidatePath('/')
  redirect('/')
}

async function submit(path: `/${string}`, body: object) {
  try {
    return await callBackend(path, await accessToken(true), {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(body),
    })
  } catch {
    return new Response(null, { status: 503 })
  }
}

export async function decide(_previous: string, form: FormData) {
  const uid = form.get('uid')
  const submissionId = form.get('submissionId')
  const choice = form.get('decision')
  const reasonValue = form.get('reason')
  const reason = typeof reasonValue === 'string' ? reasonValue.trim() : ''
  if ((choice !== 'approve' && choice !== 'reject') || typeof uid !== 'string' || !validIdentifier(uid) ||
      typeof submissionId !== 'string' || !validIdentifier(submissionId, 64) || reason.length > 240) {
    return 'Demande invalide.'
  }
  if (choice === 'reject' && !reason) return 'Précisez le motif du refus.'

  const ageApproval = choice === 'approve' && !isLegacyBackend()
  const date = form.get('verifiedBirthDate')
  if (ageApproval && (typeof date !== 'string' || !/^\d{4}-\d{2}-\d{2}$/.test(date))) {
    return 'Saisissez la date de naissance du justificatif.'
  }
  const result = await submit(`/verifications/${encodeURIComponent(uid)}/decision`, {
    submissionId, approve: choice === 'approve', reason: choice === 'reject' ? reason : '',
    ...(ageApproval ? { verifiedBirthDate: date } : {}),
  })
  if (result.status === 401) return 'Session expirée. Reconnectez-vous.'
  if (result.status === 400 && ageApproval) return 'La date ne correspond pas au profil. Vérifiez la saisie ou refusez la demande.'
  if (result.status === 403) return 'Vous ne pouvez pas examiner cette demande.'
  if (result.status === 409 || result.status === 404) return 'Cette demande a changé. Actualisez la liste.'
  if (!result.ok) return 'La décision n’a pas pu être enregistrée.'
  revalidatePath('/')
  redirect(choice === 'approve' ? '/?decision=approved' : '/?decision=rejected')
}

export async function resolveReport(_previous: string, form: FormData) {
  const id = form.get('id')
  const decision = form.get('decision')
  if (isLegacyBackend() || typeof id !== 'string' || !validIdentifier(id) ||
      (decision !== 'DISMISS' && decision !== 'HIDE_POST' && decision !== 'SUSPEND' && decision !== 'BAN')) return 'Signalement invalide.'

  const result = await submit(`/reports/${encodeURIComponent(id)}/resolve`, { decision })
  if (result.status === 401) return 'Session expirée. Reconnectez-vous.'
  if (result.status === 403) return 'Vous ne pouvez pas traiter ce signalement.'
  if (result.status === 409 || result.status === 404) return 'Ce signalement a changé. Actualisez la liste.'
  if (!result.ok) return 'Le signalement n’a pas pu être traité.'
  revalidatePath('/')
  redirect('/?view=reports&resolved=1')
}

export async function liftSanction(_previous: string, form: FormData) {
  const id = form.get('id')
  if (isLegacyBackend() || typeof id !== 'string' || !validIdentifier(id)) return 'Sanction invalide.'
  const result = await submit(`/sanctions/${encodeURIComponent(id)}/lift`, {})
  if (result.status === 401) return 'Session expirée. Reconnectez-vous.'
  if (result.status === 403) return 'Seul un modérateur peut lever cette sanction.'
  if (result.status === 409 || result.status === 404) return 'Cette sanction n’est plus active. Actualisez la liste.'
  if (!result.ok) return 'La sanction n’a pas pu être levée.'
  revalidatePath('/')
  redirect('/?view=sanctions&lifted=1')
}
