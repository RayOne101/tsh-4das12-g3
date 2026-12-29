import { useEffect, useMemo, useState } from 'react'
import {
  Check,
  GraduationCap,
  House,
  RefreshCw,
  Search,
  ShieldAlert,
  ShieldCheck,
  Truck,
} from 'lucide-react'
import { PageHeader, Panel } from '@/components/AppBits'
import { ModerationLogements } from '@/components/ModerationLogements'
import { StatCard } from '@/components/ui'
import { USE_MOCKS, listAccounts, type Profile } from '@/lib/api'
import { adminUsers } from '@/lib/data'
import { useToast } from '@/lib/toast'
import { cn } from '@/lib/utils'

type Tab = 'utilisateurs' | 'logements' | 'signalements'
type AccountRole = Profile['role']
type AccountSummary = Pick<Profile, 'id' | 'nom' | 'email' | 'role' | 'telephone' | 'verifie'>

const roleLabels: Record<AccountRole, string> = {
  ROLE_USER: 'Étudiant',
  ROLE_PROPRIETAIRE: 'Propriétaire',
  ROLE_TRANSPORTEUR: 'Transporteur',
  ROLE_ADMIN: 'Administrateur',
}

export function Admin() {
  const { toast } = useToast()
  const [tab, setTab] = useState<Tab>('utilisateurs')
  const [users, setUsers] = useState<readonly AccountSummary[] | null>(USE_MOCKS ? adminUsers : null)
  const [query, setQuery] = useState('')
  const [roleFilter, setRoleFilter] = useState<AccountRole | ''>('')
  const [refresh, setRefresh] = useState(0)
  const [loading, setLoading] = useState(!USE_MOCKS)
  const [loadFailed, setLoadFailed] = useState(false)

  useEffect(() => {
    if (USE_MOCKS) return
    const request = new AbortController()
    setLoading(true)
    setLoadFailed(false)
    listAccounts(request.signal)
      .then((accounts) => {
        if (request.signal.aborted) return
        setUsers(accounts.sort((a, b) => a.nom.localeCompare(b.nom, 'fr')))
      })
      .catch(() => {
        if (!request.signal.aborted) setLoadFailed(true)
      })
      .finally(() => {
        if (!request.signal.aborted) setLoading(false)
      })
    return () => request.abort()
  }, [refresh])

  const filteredUsers = useMemo(() => {
    const term = query.trim().toLowerCase()
    return (users ?? []).filter((user) =>
      (!roleFilter || user.role === roleFilter) &&
      `${user.nom} ${user.email} ${roleLabels[user.role]}`.toLowerCase().includes(term),
    )
  }, [users, query, roleFilter])

  const roleCount = (role: AccountRole) => users ? String(users.filter((user) => user.role === role).length) : '—'

  return (
    <>
      <PageHeader
        eyebrow="Administration"
        title="Gestion des utilisateurs & Sécurité"
        description="Consultation des comptes, vérification des logements et traitement des signalements."
        actions={!USE_MOCKS && (
          <button
            type="button"
            onClick={() => setRefresh((current) => current + 1)}
            disabled={loading}
            className="btn-ghost btn-sm"
          >
            <RefreshCw className={cn('size-3.5', loading && 'animate-spin')} />
            Actualiser
          </button>
        )}
      />

      <div className="grid grid-cols-2 gap-3 xl:grid-cols-4">
        <StatCard label="Total comptes" value={users ? String(users.length) : '—'} icon={<ShieldCheck className="size-4" />} />
        <StatCard label="Étudiants" value={roleCount('ROLE_USER')} icon={<GraduationCap className="size-4" />} />
        <StatCard label="Propriétaires" value={roleCount('ROLE_PROPRIETAIRE')} icon={<House className="size-4" />} />
        <StatCard label="Transporteurs" value={roleCount('ROLE_TRANSPORTEUR')} icon={<Truck className="size-4" />} />
      </div>

      <div className="mt-5 flex flex-wrap items-center justify-between gap-3">
        <div className="flex gap-1.5">
          {(
            [
              ['utilisateurs', 'Comptes utilisateurs'],
              ['logements', 'Logements à vérifier'],
              ['signalements', 'Signalements & Abus'],
            ] as const
          ).filter(([value]) => value !== 'logements' || !USE_MOCKS).map(([value, label]) => (
            <button
              key={value}
              type="button"
              onClick={() => setTab(value)}
              className={cn('chip', tab === value && 'chip-active')}
            >
              {label}
            </button>
          ))}
        </div>
        <span className="inline-flex items-center gap-1.5 rounded-full bg-white px-3 py-1.5 text-[10px] font-medium text-ink-soft">
          <ShieldCheck className="size-3.5 text-sage" />
          Session admin · ROLE_ADMIN
        </span>
      </div>
      {tab === 'utilisateurs' && (
        <Panel className="mt-4" padded={false}>
          <div className="flex flex-wrap items-center justify-between gap-3 border-b border-ink/[0.06] px-4 py-3">
            <div className="relative w-full max-w-xs">
              <Search className="pointer-events-none absolute left-3 top-1/2 size-3.5 -translate-y-1/2 text-ink-soft" />
              <input
                value={query}
                onChange={(e) => setQuery(e.target.value)}
                aria-label="Rechercher un compte"
                placeholder="Rechercher un compte…"
                className="h-9 w-full rounded-full bg-cream pl-9 pr-3 text-[11.5px] focus:outline-none"
              />
            </div>
            <select
              value={roleFilter}
              onChange={(e) => setRoleFilter(e.target.value as AccountRole | '')}
              aria-label="Filtrer les comptes par rôle"
              className="h-9 rounded-full border border-ink/10 bg-white px-3 text-[11.5px]"
            >
              <option value="">Tous les rôles</option>
              {Object.entries(roleLabels).map(([value, label]) => (
                <option key={value} value={value}>{label}</option>
              ))}
            </select>
          </div>

          {loadFailed && (
            <p role="alert" className="border-b border-ink/[0.06] px-4 py-3 text-[11px] text-rust">
              Impossible de charger les comptes. Utilisez le bouton Actualiser pour réessayer.
            </p>
          )}
          <div className="overflow-x-auto" aria-busy={loading}>
            <table className="w-full min-w-[32rem] text-left">
              <thead>
                <tr className="border-b border-ink/[0.06] text-[9px] uppercase tracking-[0.1em] text-ink-soft">
                  <th className="px-4 py-2.5 font-semibold">Utilisateur</th>
                  <th className="px-3 py-2.5 font-semibold">Rôle</th>
                  <th className="px-3 py-2.5 font-semibold">Téléphone</th>
                  <th className="px-4 py-2.5 font-semibold">Vérifié</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-ink/[0.05]">
                {filteredUsers.map((user) => (
                  <tr key={user.id} className="text-[11px] transition hover:bg-cream/40">
                    <td className="px-4 py-3">
                      <p className="font-semibold">{user.nom}</p>
                      <p className="text-[9.5px] text-ink-soft">{user.email}</p>
                    </td>
                    <td className="px-3 py-3 text-ink-soft">{roleLabels[user.role]}</td>
                    <td className="px-3 py-3 text-ink-soft">{user.telephone ?? '—'}</td>
                    <td className="px-4 py-3">
                      {user.verifie ? (
                        <span className="inline-flex items-center gap-1 text-[9.5px] font-semibold text-sage">
                          <Check className="size-3" /> Oui
                        </span>
                      ) : (
                        <span className="text-[9.5px] text-ink-soft">Non</span>
                      )}
                    </td>
                  </tr>
                ))}
                {filteredUsers.length === 0 && !loadFailed && (
                  <tr>
                    <td colSpan={4} className="px-4 py-6 text-center text-[11px] text-ink-soft">
                      {loading ? 'Chargement des comptes…' : 'Aucun compte trouvé.'}
                    </td>
                  </tr>
                )}
              </tbody>
            </table>
          </div>

          {USE_MOCKS && (
            <p className="border-t border-ink/[0.06] bg-cream/60 px-4 py-3 text-[9.5px] text-ink-soft">
              Comptes de démonstration.
            </p>
          )}
        </Panel>
      )}

      {tab === 'logements' && <ModerationLogements key={refresh} />}

      {tab === 'signalements' && (
        <div className="mt-4 space-y-3">
          {[
            {
              id: 's1',
              title: 'Tentative de paiement hors plateforme',
              detail: 'Le propriétaire demande un acompte de 200 DT par virement avant visite.',
              target: 'Slim Jaziri · Duplex proche du lac',
              severity: 'Prioritaire',
              date: '16 nov.',
            },
            {
              id: 's2',
              title: 'Photos non conformes',
              detail: 'Les images semblent provenir d’un autre site. Vérification manuelle demandée.',
              target: 'Nadia Ferchichi · Chambre meublée',
              severity: 'À examiner',
              date: '15 nov.',
            },
          ].map((report) => (
            <article key={report.id} className="flex flex-wrap items-start gap-4 rounded-[1.5rem] border border-ink/[0.07] bg-white p-5">
              <span
                className={cn(
                  'grid size-10 shrink-0 place-items-center rounded-full',
                  report.severity === 'Prioritaire' ? 'bg-rust-soft text-rust' : 'bg-clay-soft text-clay-deep',
                )}
              >
                <ShieldAlert className="size-5" />
              </span>
              <div className="min-w-0 flex-1">
                <div className="flex flex-wrap items-center gap-2">
                  <h3 className="text-[13.5px] font-semibold">{report.title}</h3>
                  <span
                    className={cn(
                      'rounded-full px-2 py-0.5 text-[9px] font-semibold',
                      report.severity === 'Prioritaire' ? 'bg-rust-soft text-rust' : 'bg-cream-deep text-ink-soft',
                    )}
                  >
                    {report.severity}
                  </span>
                  <span className="text-[9.5px] text-ink-soft">{report.date}</span>
                </div>
                <p className="mt-1 text-[11px] leading-relaxed text-ink-soft">{report.detail}</p>
                <p className="mt-1.5 text-[9.5px] font-medium text-ink-soft">{report.target}</p>
              </div>
              <button
                type="button"
                onClick={() => toast('Signalement traité et journalisé', 'success')}
                className="btn-ink btn-sm !min-h-8 !px-3 !text-[10.5px]"
              >
                Traiter
              </button>
            </article>
          ))}
        </div>
      )}
    </>
  )
}
