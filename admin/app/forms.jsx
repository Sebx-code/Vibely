'use client'

import { useActionState } from 'react'
import { login, decide } from './actions'

export function LoginForm() {
  const [error, submit, pending] = useActionState(login, '')
  return <form action={submit}>
    <label>Adresse e-mail<input name="email" type="email" autoComplete="username" required /></label>
    <label>Mot de passe<input name="password" type="password" autoComplete="current-password" required /></label>
    {error && <p role="alert">{error}</p>}
    <button disabled={pending}>{pending ? 'Connexion…' : 'Se connecter'}</button>
  </form>
}

export function ReviewForm({ uid, submissionId }) {
  const [error, submit, pending] = useActionState(decide, '')
  return <form action={submit}>
    <input type="hidden" name="uid" value={uid} />
    <input type="hidden" name="submissionId" value={submissionId} />
    <label>Motif à transmettre en cas de refus<textarea name="reason" maxLength={240} rows={2} /></label>
    {error && <p role="alert">{error}</p>}
    <div className="actions">
      <button name="decision" value="approve" disabled={pending}>Valider le statut</button>
      <button name="decision" value="reject" className="secondary" disabled={pending}>Demander une nouvelle preuve</button>
    </div>
  </form>
}
