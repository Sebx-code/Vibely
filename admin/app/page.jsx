import Link from 'next/link'
import { cookies } from 'next/headers'
import { callBackend, sessionCookie } from './backend'
import { logout } from './actions'
import { LoginForm, ReviewForm } from './forms'

export const dynamic = 'force-dynamic'

export default async function ReviewPage({ searchParams }) {
  const session = (await cookies()).has(sessionCookie)
  const response = session ? await callBackend('').catch(() => null) : null
  if (!session || response?.status === 401) return <main className="login">
    <p className="brand">Tinder · Administration</p><h1>Connexion</h1>
    <p>Accès réservé à l’équipe de vérification étudiante.</p><LoginForm />
  </main>
  const requests = response?.ok ? await response.json() : []
  const { request, decision } = await searchParams
  const selected = requests.find(item => item.submissionId === request)
  return <>
    <header><span className="brand">Tinder · Administration</span><form action={logout}><button className="secondary">Déconnexion</button></form></header>
    <main>
      <h1>Vérification étudiante</h1>
      {decision === 'approved' && <p role="status">Statut validé. Le fil est ouvert à cet étudiant.</p>}
      {decision === 'rejected' && <p role="status">Nouvelle preuve demandée. Le motif est disponible dans l’application.</p>}
      {!response?.ok ? <p role="alert">{response?.status === 403 ? 'Accès réservé aux administrateurs autorisés.' : 'La liste est indisponible.'}</p> :
        <div className="columns"><section>
          <h2>Demandes en attente</h2>
          {requests.length === 0 && <p>Aucune demande en attente.</p>}
          <ul>{requests.map(item => <li key={item.submissionId}>
            <Link href={'/?request=' + encodeURIComponent(item.submissionId)} prefetch={false}>{item.displayName}</Link>
            <small>{new Intl.DateTimeFormat('fr-CM', {dateStyle:'medium', timeStyle:'short', timeZone:'Africa/Douala'}).format(item.submittedAt)}</small>
          </li>)}</ul><a href="/">Actualiser la liste</a>
        </section>{selected && <section key={selected.submissionId}>
          <h2>{selected.displayName}</h2>
          <p>Vérifiez l’établissement et l’année de validité sur le justificatif.</p>
          <img className="proof" src={'/proofs/' + encodeURIComponent(selected.uid) + '/' + encodeURIComponent(selected.submissionId)} alt="Justificatif étudiant à examiner" />
          <ReviewForm uid={selected.uid} submissionId={selected.submissionId} />
        </section>}</div>}
    </main>
  </>
}
