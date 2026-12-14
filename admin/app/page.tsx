import Link from 'next/link'
import { accessToken } from '../lib/auth'
import { readBackend } from '../lib/backend'
import { isLegacyBackend } from '../lib/environment'
import { logout } from './actions'
import { LoginForm, ReportForm, ReviewForm, LiftForm } from './forms'

export const dynamic = 'force-dynamic'

type SearchParams = Record<string, string | string[] | undefined>
type ReviewItem = { uid: string; submissionId: string; displayName: string; submittedAt: number }
type Report = {
  id: string; subject: string; reason: string; createdAt: string
  kind: 'ACCOUNT' | 'POST'; displayName: string; context: string; canSanction: boolean
}
type Sanction = { id: string; subject: string; displayName: string; imposedAt: string; expiresAt?: string | null }
type AuditEntry = { action: string; subject: string; createdAt: string; actor: string; reportId?: string }
const actions: Record<string, string> = {
  SUSPEND: 'Suspension de 7 jours', BAN: 'Bannissement', LIFT: 'Sanction levée',
  DISMISS: 'Classé sans suite', HIDE_POST: 'Publication masquée', VERIFIED: 'Âge validé', REJECTED: 'Justificatif refusé',
}
type Overview = Record<'profiles' | 'verified' | 'posts' | 'circles' | 'pending' | 'reports', number>

const navigation = {
  overview: 'Tableau de bord',
  verifications: 'Vérification de l’âge',
  reports: 'Signalements',
  sanctions: 'Sanctions',
  audit: 'Historique administratif',
} as const
type View = keyof typeof navigation

const metrics: { key: keyof Overview; label: string; href?: string }[] = [
  { key: 'profiles', label: 'Profils' },
  { key: 'verified', label: 'Âges vérifiés' },
  { key: 'pending', label: 'Vérifications en attente', href: '/?view=verifications' },
  { key: 'posts', label: 'Publications' },
  { key: 'circles', label: 'Cercles' },
  { key: 'reports', label: 'Signalements en attente', href: '/?view=reports' },
]
const dateFormat = new Intl.DateTimeFormat('fr-CM', { dateStyle: 'medium', timeStyle: 'short', timeZone: 'Africa/Douala' })
const numberFormat = new Intl.NumberFormat('fr-CM')

function resolveView(params: SearchParams, legacy: boolean): View {
  if (legacy || params.request || params.decision) return 'verifications'
  if (params.view === 'verifications' || params.view === 'reports' || params.view === 'sanctions' || params.view === 'audit') return params.view
  return 'overview'
}

function dateLabel(value: number | string) {
  const date = new Date(value)
  return Number.isNaN(date.valueOf()) ? 'Date inconnue' : dateFormat.format(date)
}

function Wordmark() {
  return <div className="flex items-center gap-3">
    <svg className="wordmark-mark" viewBox="0 0 24 24" aria-hidden="true"><rect x="2" y="2" width="20" height="20" rx="7" fill="#6C4CF1"/><path d="M5.5 7H9L12 14L15 7H18.5L13.5 18H10.5Z" fill="white"/><circle cx="20" cy="4" r="2.6" fill="#C5F36B"/></svg>
    <div><p className="wordmark">vibely</p><p className="muted text-sm font-semibold">Administration</p></div>
  </div>
}

function SignIn({ unavailable = false }: { unavailable?: boolean }) {
  return <main className="grid min-h-dvh place-items-center px-5 py-10">
    <div className="panel w-full max-w-[27rem] space-y-7 p-7 sm:p-9">
      <Wordmark />
      <div className="space-y-2">
        <h1>Connexion</h1>
        <p className="muted">Accès réservé à l’équipe d’administration.</p>
      </div>
      {unavailable && <p className="feedback error" role="alert">Le service de connexion est indisponible.</p>}
      <LoginForm />
    </div>
  </main>
}

function OverviewSection({ overview }: { overview: Overview }) {
  return <dl className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
    {metrics.map(({ key, label, href }) => <div className="panel grid content-between gap-4 p-5" key={key}>
      <dt className="muted text-sm font-bold">{href ? <Link className="text-link" href={href} prefetch={false}>{label}</Link> : label}</dt>
      <dd className="text-4xl font-extrabold tracking-tight tabular-nums">{numberFormat.format(overview[key])}</dd>
    </div>)}
  </dl>
}

function VerificationSection({ requests, params }: { requests: ReviewItem[]; params: SearchParams }) {
  const selected = requests.find(item => item.submissionId === params.request)
  return <>
    {params.decision === 'approved' && <p className="feedback success" role="status">Vérification validée.</p>}
    {params.decision === 'rejected' && <p className="feedback success" role="status">Nouvelle preuve demandée. Le motif est disponible dans l’application.</p>}
    <div className="grid items-start gap-4 lg:grid-cols-[minmax(17rem,1fr)_minmax(0,1.65fr)]">
      <section className="panel overflow-hidden">
        <h2 className="px-5 py-4">Demandes en attente</h2>
        {requests.length === 0 && <p className="muted px-5 pb-5">Aucune demande en attente.</p>}
        <ul className="rows">
          {requests.map(item => <li key={item.submissionId}>
            <Link
              className="review-link"
              href={'/?request=' + encodeURIComponent(item.submissionId)}
              aria-current={item === selected ? 'true' : undefined}
              prefetch={false}
            >
              <span className="font-bold">{item.displayName}</span>
              <span className="muted text-sm">{dateLabel(item.submittedAt)}</span>
            </Link>
          </li>)}
        </ul>
        <div className="border-t border-line px-5 py-3"><a className="text-link text-sm" href="/?view=verifications">Actualiser la liste</a></div>
      </section>
      {selected && <section className="panel grid gap-4 p-5 sm:p-6" key={selected.submissionId}>
        <div className="grid gap-1">
          <h2>{selected.displayName}</h2>
          <p className="muted text-sm">{isLegacyBackend() ? 'Examinez le justificatif.' : 'Vérifiez la date de naissance sur le document. Seuls les 18–35 ans peuvent participer. Ne recopiez aucune donnée personnelle dans le motif.'}</p>
        </div>
        {/* A direct same-origin request keeps the protected JPEG out of Next's image cache. */}
        {/* eslint-disable-next-line @next/next/no-img-element */}
        <img className="w-full rounded-xl border border-line bg-canvas"
          src={'/proofs/' + encodeURIComponent(selected.uid) + '/' + encodeURIComponent(selected.submissionId)}
          alt="Justificatif privé à examiner" />
        <ReviewForm key={selected.submissionId} ageReview={!isLegacyBackend()} uid={selected.uid} submissionId={selected.submissionId} />
      </section>}
      {params.request && !selected && <p className="panel muted p-5">Cette demande ne figure plus dans la liste.</p>}
    </div>
  </>
}

function ReportsSection({ reports, resolved }: { reports: Report[]; resolved: boolean }) {
  return <>
    {resolved && <p className="feedback success" role="status">Signalement traité.</p>}
    {reports.length === 0
      ? <p className="panel muted p-5">Aucun signalement en attente.</p>
      : <ul className="panel rows overflow-hidden">
        {reports.map(report => <li className="grid gap-4 p-5 sm:p-6" key={report.id}>
          <div className="grid gap-2">
            <h2 className="wrap-anywhere">{report.kind === 'POST' ? 'Publication de ' : 'Compte de '}{report.displayName}</h2>
            <p className="muted text-sm wrap-anywhere">{report.subject}</p>
            {report.context && <blockquote className="border-l-2 border-line pl-3 wrap-anywhere whitespace-pre-wrap">{report.context}</blockquote>}
            <p className="text-sm font-bold">Motif du signalement</p>
            <time className="muted text-sm" dateTime={report.createdAt}>{dateLabel(report.createdAt)}</time>
            <p className="wrap-anywhere whitespace-pre-wrap">{report.reason}</p>
          </div>
          <ReportForm id={report.id} post={report.kind === "POST"} canSanction={report.canSanction} />
        </li>)}
      </ul>}
  </>
}

function SanctionsSection({ items, lifted }: { items: Sanction[]; lifted: boolean }) {
  return <>
    {lifted && <p className="feedback success" role="status">Sanction levée. Les critères d’accès habituels s’appliquent à nouveau.</p>}
    {items.length === 0 ? <p className="panel muted p-5">Aucune sanction active.</p> :
      <ul className="panel rows overflow-hidden">
        {items.map(item => <li className="grid gap-3 p-5 sm:p-6" key={item.id}>
          <h2 className="wrap-anywhere">{item.displayName}</h2>
          <p className="muted text-sm wrap-anywhere">{item.subject}</p>
          <p className="font-bold">{item.expiresAt ? 'Suspension jusqu’au ' + dateLabel(item.expiresAt) : 'Bannissement sans échéance'}</p>
          <p className="muted text-sm">Depuis le {dateLabel(item.imposedAt)} · Heure de Douala</p>
          <LiftForm id={item.id} />
        </li>)}
      </ul>}
  </>
}

function AuditSection({ entries }: { entries: AuditEntry[] }) {
  return entries.length === 0
    ? <p className="panel muted p-5">Aucune action administrative enregistrée.</p>
    : <div className="panel overflow-x-auto">
      <table className="w-full text-left text-sm">
        <thead className="muted bg-canvas"><tr>
          <th className="px-5 py-3" scope="col">Action</th>
          <th className="px-5 py-3" scope="col">Cible</th>
          <th className="px-5 py-3" scope="col">Date à Douala</th>
        </tr></thead>
        <tbody className="rows">
          {entries.map((entry, index) => <tr key={entry.createdAt + '-' + index}>
            <td className="px-5 py-3 font-semibold">{actions[entry.action] ?? entry.action}
              <div className="muted text-xs wrap-anywhere">Par {entry.actor}</div></td>
            <td className="px-5 py-3 wrap-anywhere">{entry.subject}
              {entry.reportId && <div className="muted text-xs">Signalement {entry.reportId}</div>}</td>
            <td className="muted whitespace-nowrap px-5 py-3"><time dateTime={entry.createdAt}>{dateLabel(entry.createdAt)}</time></td>
          </tr>)}
        </tbody>
      </table>
    </div>
}

async function loadView(view: View, token: string, params: SearchParams) {
  switch (view) {
    case 'overview': {
      const { status, data } = await readBackend<Overview>('/overview', token)
      return { status, content: data && <OverviewSection overview={data} /> }
    }
    case 'verifications': {
      const { status, data } = await readBackend<ReviewItem[]>('/verifications', token)
      return { status, content: data && <VerificationSection requests={data} params={params} /> }
    }
    case 'reports': {
      const { status, data } = await readBackend<Report[]>('/reports', token)
      return { status, content: data && <ReportsSection reports={data} resolved={params.resolved === '1'} /> }
    }
    case 'sanctions': {
      const { status, data } = await readBackend<Sanction[]>('/sanctions', token)
      if (status === 403) {
        const access = await readBackend<Overview>('/overview', token)
        if (access.data) return { status: 200, content: <p className="panel muted p-5">Seuls les modérateurs de comptes peuvent consulter et lever les sanctions.</p> }
      }
      return { status, content: data && <SanctionsSection items={data} lifted={params.lifted === '1'} /> }
    }
    case 'audit': {
      const { status, data } = await readBackend<AuditEntry[]>('/audit', token)
      return { status, content: data && <AuditSection entries={data} /> }
    }
  }
}

export default async function AdminPage({ searchParams }: { searchParams: Promise<SearchParams> }) {
  const params = await searchParams
  const session = await accessToken().then(token => ({ token })).catch(() => null)
  if (!session?.token) return <SignIn unavailable={session === null} />
  const legacy = isLegacyBackend()
  const view = resolveView(params, legacy)
  const { status, content } = await loadView(view, session.token, params)
  if (status === 401) return <SignIn />
  const views: View[] = legacy ? ['verifications'] : ['overview', 'verifications', 'reports', 'sanctions', 'audit']

  return <div className="min-h-dvh">
    <a className="skip-link" href="#main">Aller au contenu</a>
    <header className="border-b border-line bg-surface">
      <div className="frame flex flex-wrap items-center justify-between gap-4 py-4">
        <Wordmark />
        <form action={logout}><button className="button">Déconnexion</button></form>
      </div>
      {status !== 403 && <nav className="frame flex flex-wrap gap-x-5 gap-y-1" aria-label="Administration">
        {views.map(section => <Link className="nav-link" aria-current={section === view ? 'page' : undefined}
          href={section === 'overview' ? '/' : '/?view=' + section} prefetch={false} key={section}>{navigation[section]}</Link>)}
      </nav>}
    </header>
    <main id="main" className="frame grid gap-5 py-8 sm:py-11">
      <h1>{navigation[view]}</h1>
      {content ?? <p className="feedback error" role="alert">
        {status === 403 ? 'Accès réservé aux administrateurs autorisés.' : 'Cette section est indisponible. Actualisez la page.'}
      </p>}
    </main>
  </div>
}
