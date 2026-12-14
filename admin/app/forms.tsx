'use client'

import { useActionState } from 'react'
import { decide, login, resolveReport, liftSanction } from './actions'

export function LoginForm() {
  const [error, submit, pending] = useActionState(login, '')
  return <form className="grid gap-4" action={submit}>
    <label className="grid gap-2 text-sm font-bold">
      Adresse e-mail
      <input className="field" name="email" type="email" autoComplete="username" maxLength={254} required />
    </label>
    <label className="grid gap-2 text-sm font-bold">
      Mot de passe
      <input className="field" name="password" type="password" autoComplete="current-password" maxLength={4096} required />
    </label>
    {error && <p className="feedback error" role="alert">{error}</p>}
    <button className="button primary mt-1" disabled={pending}>{pending ? 'Connexion…' : 'Se connecter'}</button>
  </form>
}

export function ReviewForm({ uid, submissionId, ageReview }: { uid: string; submissionId: string; ageReview: boolean }) {
  const [error, submit, pending] = useActionState(decide, '')
  return <form className="grid gap-4" action={submit}>
    <input type="hidden" name="uid" value={uid} />
    <input type="hidden" name="submissionId" value={submissionId} />
    {ageReview && <label className="grid gap-2 text-sm font-bold">
      Date de naissance lue sur le document
      <input className="field" name="verifiedBirthDate" type="date" autoComplete="off" required />
      <span className="muted text-sm font-normal">La date doit correspondre au profil. Si elle est illisible, demandez une nouvelle preuve.</span>
    </label>}
    <label className="grid gap-2 text-sm font-bold">
      Motif à transmettre en cas de refus
      <textarea className="field resize-y" name="reason" maxLength={240} rows={3} />
    </label>
    {error && <p className="feedback error" role="alert">{error}</p>}
    <div className="flex flex-wrap gap-2">
      <button className="button primary" name="decision" value="approve" disabled={pending}>{ageReview ? 'Valider l’âge' : 'Valider le statut'}</button>
      <button className="button" name="decision" value="reject" formNoValidate disabled={pending}>Demander une nouvelle preuve</button>
    </div>
  </form>
}

export function ReportForm({ id, post, canSanction }: { id: string; post: boolean; canSanction: boolean }) {
  const [error, submit, pending] = useActionState(resolveReport, '')
  return <form className="grid gap-3" action={submit}>
    <input type="hidden" name="id" value={id} />
    {error && <p className="feedback error" role="alert">{error}</p>}
    <div className="flex flex-wrap gap-2">
      <button className="button" name="decision" value="DISMISS" disabled={pending}>Classer sans suite</button>
      {post && <button className="button danger" name="decision" value="HIDE_POST" disabled={pending}
        onClick={event => { if (!window.confirm('Masquer cette publication pour toute la communauté ?')) event.preventDefault() }}>
        Masquer la publication</button>}
      {canSanction && <>
        <button className="button danger" name="decision" value="SUSPEND" disabled={pending}
          onClick={event => { if (!window.confirm('Suspendre ce compte pendant 7 jours ? Son accès à la communauté sera coupé.')) event.preventDefault() }}>
          Suspendre 7 jours</button>
        <button className="button danger" name="decision" value="BAN" disabled={pending}
          onClick={event => { if (!window.confirm('Bannir ce compte sans date de fin ? Seul un modérateur pourra lever la sanction.')) event.preventDefault() }}>
          Bannir</button>
      </>}
    </div>
    {!post && !canSanction && <p className="muted text-sm">Sanction indisponible pour ce compte ou votre rôle. Vous pouvez laisser la demande ouverte.</p>}
  </form>
}

export function LiftForm({ id }: { id: string }) {
  const [error, submit, pending] = useActionState(liftSanction, '')
  return <form action={submit} className="grid justify-items-start gap-2">
    <input type="hidden" name="id" value={id} />
    {error && <p className="feedback error" role="alert">{error}</p>}
    <button className="button" disabled={pending}
      onClick={event => { if (!window.confirm('Lever la sanction de ce compte dès maintenant ?')) event.preventDefault() }}>
      Lever la sanction</button>
  </form>
}
