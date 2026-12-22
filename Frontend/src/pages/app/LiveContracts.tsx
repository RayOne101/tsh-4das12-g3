import { useEffect, useState, type FormEvent } from 'react'
import { useSearchParams } from 'react-router-dom'
import { Copy, CreditCard, Download, ExternalLink, FileText, Plus, Receipt, RefreshCw, Wallet } from 'lucide-react'
import { PageHeader, Panel } from '@/components/AppBits'
import { Modal } from '@/components/Modal'
import { EmptyState, Pill, StatCard } from '@/components/ui'
import { contratsApi, type Bail, type NouveauBail, type Paiement } from '@/lib/api'
import { useToast } from '@/lib/toast'
import { cn } from '@/lib/utils'

const tabs = ['Contrats', 'Paiements', 'Reçus'] as const
type Tab = (typeof tabs)[number]
const statutsBail = { BROUILLON: 'Brouillon', ACTIF: 'Actif sur TSH', RESILIE: 'Résilié', CLOTURE: 'Clôturé' }
const statutsPaiement = { EN_ATTENTE: 'En attente', VALIDE: 'Validé', ECHOUE: 'Échoué', REMBOURSE: 'Remboursé' }
const types = { DEPOT_GARANTIE: 'Dépôt de garantie', LOYER: 'Loyer', CHARGES: 'Charges' }
const devise = new Intl.NumberFormat('fr-TN', { minimumFractionDigits: 3, maximumFractionDigits: 3 })
const montant = (value: number) => `${devise.format(value)} DT`
const date = (iso: string) => iso.slice(0, 10).split('-').reverse().join('/')
const reference = (id: string) => 'Bail ' + id.slice(0, 8).toUpperCase()
const uuid = '[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}'

function BailForm({ subject, busy, onSave }: {
  subject: string
  busy: boolean
  onSave: (data: NouveauBail) => void
}) {
  const [locataire, setLocataire] = useState(true)
  const [debut, setDebut] = useState('')
  const [error, setError] = useState('')

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    const autre = String(form.get('autre')).toLowerCase()
    const fin = String(form.get('fin'))
    if (autre === subject.toLowerCase()) return setError('Choisis une autre personne pour ce bail.')
    if (fin <= debut) return setError('La fin du bail doit suivre sa date de début.')
    setError('')
    onSave({
      logementId: String(form.get('logement')),
      locataireId: locataire ? subject : autre,
      proprietaireId: locataire ? autre : subject,
      loyerMensuel: Number(form.get('loyer')),
      depotGarantie: Number(form.get('depot')),
      dateDebut: debut,
      dateFin: fin,
    })
  }

  return (
    <form onSubmit={submit} className="space-y-4 text-sm">
      <label className="block">
        <span className="field-label">Mon rôle dans ce bail</span>
        <select className="field" value={locataire ? 'locataire' : 'proprietaire'}
          onChange={(event) => setLocataire(event.target.value === 'locataire')}>
          <option value="locataire">Locataire</option>
          <option value="proprietaire">Propriétaire</option>
        </select>
      </label>
      <label className="block">
        <span className="field-label">Identifiant {locataire ? 'du propriétaire' : 'du locataire'}</span>
        <input name="autre" className="field" required pattern={uuid} placeholder="UUID du compte Keycloak" />
        <span className="mt-1 block text-xs text-ink-soft">L’autre personne peut le copier depuis son espace Contrats.</span>
      </label>
      <label className="block">
        <span className="field-label">Identifiant du logement</span>
        <input name="logement" className="field" required pattern={uuid} placeholder="UUID du logement" />
      </label>
      <div className="grid gap-3 sm:grid-cols-2">
        <label><span className="field-label">Loyer mensuel (DT)</span>
          <input className="field" name="loyer" type="number" min="0.01" max="999999999.999" step="0.001" required />
        </label>
        <label><span className="field-label">Dépôt de garantie (DT)</span>
          <input className="field" name="depot" type="number" min="0" max="999999999.999" step="0.001" defaultValue="0" required />
        </label>
        <label><span className="field-label">Début du bail</span>
          <input className="field" type="date" value={debut} onChange={(event) => setDebut(event.target.value)} required />
        </label>
        <label><span className="field-label">Fin du bail</span>
          <input className="field" type="date" name="fin" min={debut} required />
        </label>
      </div>
      {error && <p role="alert" className="text-rust">{error}</p>}
      <button className="btn-primary w-full" disabled={busy}>Créer le brouillon</button>
    </form>
  )
}

function HostedCheckout({ url, stripeEur, busy, onCheck }: {
  url: string
  stripeEur: number | null
  busy: boolean
  onCheck: () => void
}) {
  const [awaitingReturn, setAwaitingReturn] = useState(false)
  const stripe = stripeEur != null
  const provider = stripe ? 'Stripe' : 'Konnect'
  useEffect(() => {
    if (!awaitingReturn || busy) return
    function onReturn() {
      setAwaitingReturn(false)
      onCheck()
    }
    window.addEventListener('focus', onReturn, { once: true })
    return () => window.removeEventListener('focus', onReturn)
  }, [awaitingReturn, busy, onCheck])

  return (
    <div className="space-y-4">
      <div className="rounded-2xl bg-white p-4">
        <p className="flex items-center gap-2 font-semibold"><CreditCard className="size-5 text-sage" />
          {stripe ? 'Stripe Checkout · Test' : 'Konnect Sandbox'}</p>
        {stripe && <div className="mt-3 rounded-xl bg-cream p-3">
          <p className="font-semibold">Montant sur Stripe · {stripeEur.toLocaleString('fr-FR', { style: 'currency', currency: 'EUR' })}</p>
          <p className="text-xs text-ink-soft">Taux fictif de démonstration · 1 € = 3,400 DT</p>
        </div>}
        <p className="mt-2 text-ink-soft">Utilise uniquement une carte de test sur {provider}. Aucun débit réel.</p>
        {stripe && <p className="mt-2">Pour un succès, saisis <strong className="whitespace-nowrap">4242 4242 4242 4242</strong>,
          une date future et trois chiffres pour le CVC.</p>}
        <a className="mt-3 inline-flex items-center gap-1 font-semibold text-sage underline"
          href={stripe ? 'https://docs.stripe.com/testing' : 'https://docs.konnect.network/docs/fr/overview/environments'}
          target="_blank" rel="noreferrer">
          Voir les cartes de test {provider} <ExternalLink className="size-3.5" />
        </a>
      </div>
      <a className={cn('btn-primary w-full', busy && 'pointer-events-none opacity-50')}
        href={busy ? undefined : url} target={stripe ? '_self' : '_blank'} rel="noreferrer" onClick={() => setAwaitingReturn(!stripe)}>
        Payer par carte sur {provider} <ExternalLink className="size-4" />
      </a>
      <p>Au retour sur TSH, le serveur vérifiera le paiement auprès de {provider}.</p>
      <button disabled={busy} className="btn-ghost w-full" onClick={() => {
        setAwaitingReturn(false)
        onCheck()
      }}>
        <RefreshCw className={cn('size-4', busy && 'animate-spin')} />
        {busy ? 'Vérification en cours…' : 'Vérifier le paiement'}
      </button>
    </div>
  )
}

export function LiveContracts({ subject }: { subject: string }) {
  const { toast } = useToast()
  const [params, setParams] = useSearchParams()
  const stripeReturn = params.get('stripe')
  const [tab, setTab] = useState<Tab>('Contrats')
  const [baux, setBaux] = useState<Bail[]>([])
  const [paiements, setPaiements] = useState<Paiement[]>([])
  const [filtre, setFiltre] = useState('')
  const [creating, setCreating] = useState(false)
  const [detail, setDetail] = useState<Bail | null>(null)
  const [checkout, setCheckout] = useState<Paiement | null>(null)
  const [checkoutMessage, setCheckoutMessage] = useState('')
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const [revision, setRevision] = useState(0)

  function refresh() {
    setLoading(true)
    setRevision((value) => value + 1)
  }

  useEffect(() => {
    const controller = new AbortController()
    const signal = controller.signal
    setError('')
    Promise.all([contratsApi.lister(signal), contratsApi.historique(signal)])
      .then(([leases, payments]) => {
        if (signal.aborted) return
        setBaux(leases)
        setPaiements(payments)
        if (stripeReturn) {
          const payment = payments.find((p) => p.id === stripeReturn && p.modePaiement === 'STRIPE' && p.payeurId === subject)
          const next = new URLSearchParams(params)
          next.delete('stripe')
          setParams(next, { replace: true })
          if (payment) {
            showPayments(payment.contratId)
            if (payment.statut === 'EN_ATTENTE') {
              setCheckout(payment)
              confirmer(payment)
            } else {
              toast(statutsPaiement[payment.statut], payment.statut === 'VALIDE' ? 'success' : 'info')
            }
          }
        }
      })
      .catch((err: Error) => {
        if (!signal.aborted) setError(err.message)
      })
      .finally(() => {
        if (!signal.aborted) setLoading(false)
      })
    return () => controller.abort()
  }, [revision])

  async function run(action: () => Promise<void>) {
    if (busy) return
    setBusy(true)
    try {
      await action()
    } catch (err) {
      toast(err instanceof Error ? err.message : 'Opération impossible', 'error')
    } finally {
      setBusy(false)
    }
  }

  function showPayments(id: string) {
    setFiltre(id)
    setTab('Paiements')
  }

  function initier(bail: Bail, type: 'LOYER' | 'DEPOT_GARANTIE') {
    const somme = type === 'LOYER' ? bail.loyerMensuel : bail.depotGarantie
    void run(async () => {
      const paiement = await contratsApi.initier(bail.id, type, somme)
      setPaiements((current) => [paiement, ...current])
      showPayments(bail.id)
      setCheckout(paiement)
    })
  }

  function confirmer(paiement: Paiement, resultat?: 'VALIDE' | 'ECHOUE') {
    void run(async () => {
      setCheckoutMessage('')
      let updated: Paiement
      try {
        updated = resultat
          ? await contratsApi.simuler(paiement.id, resultat)
          : await contratsApi.actualiser(paiement.id)
      } catch (err) {
        setCheckoutMessage(err instanceof Error ? err.message : 'Vérification impossible. Réessaie dans un instant.')
        return
      }
      setPaiements((current) => current.map((p) => p.id === updated.id ? updated : p))
      if (updated.statut === 'EN_ATTENTE') {
        setCheckoutMessage('Confirmation en attente. Vérifie à nouveau dans quelques instants.')
        return
      }
      setCheckout(null)
      if (paiement.simulationACloturer && updated.statut === 'ECHOUE') {
        setTab('Contrats')
        toast('Simulation clôturée. Tu peux maintenant lancer un nouveau paiement.', 'info')
        return
      }
      toast(statutsPaiement[updated.statut], updated.statut === 'VALIDE' ? 'success' : 'info')
    })
  }

  const visibles = paiements.filter((p) => (!filtre || p.contratId === filtre) && (tab !== 'Reçus' || p.recu))
  const valides = paiements.filter((p) => p.statut === 'VALIDE')
  const total = valides.reduce((sum, p) => sum + Math.round(p.montant * 1000), 0) / 1000

  return (
    <>
      <PageHeader eyebrow="Location" title="Contrats & paiements" actions={
        <>
          <button className="btn-ghost btn-sm" disabled={busy || loading} onClick={refresh} aria-label="Actualiser">
            <RefreshCw className="size-4" />
          </button>
          <button className="btn-primary btn-sm" disabled={busy || loading || !!error} onClick={() => setCreating(true)}>
            <Plus className="size-4" /> Nouveau bail
          </button>
        </>
      } />
      <button className="mb-5 flex max-w-full items-center gap-2 text-left text-xs text-ink-soft"
        onClick={() => run(async () => {
          await navigator.clipboard.writeText(subject)
          toast('Identifiant copié', 'success')
        })}>
        <Copy className="size-4 shrink-0" /><span className="break-all">Mon identifiant · {subject}</span>
      </button>

      {loading ? <p role="status">Chargement des baux…</p> : error ? (
        <Panel><p role="alert">Chargement impossible · {error}</p>
          <button className="btn-ink btn-sm mt-4" onClick={refresh}>Réessayer</button>
        </Panel>
      ) : (
        <>
          <div className="grid gap-3 sm:grid-cols-3">
            <StatCard label="Baux actifs" value={String(baux.filter((b) => b.statut === 'ACTIF').length)} icon={<FileText className="size-4" />} />
            <StatCard label="Paiements validés" value={montant(total)} icon={<Wallet className="size-4" />}
              hint={valides.some((p) => p.modePaiement) ? 'Inclut les paiements de test' : undefined} />
            <StatCard label="Reçus disponibles" value={String(paiements.filter((p) => p.recu).length)} icon={<Receipt className="size-4" />} />
          </div>
          <div className="my-5 flex flex-wrap items-center justify-between gap-3">
            <div className="flex flex-wrap gap-1.5">
              {tabs.map((value) => (
                <button key={value} aria-pressed={tab === value}
                  onClick={() => setTab(value)} className={cn('chip', tab === value && 'chip-active')}>{value}</button>
              ))}
            </div>
            {tab !== 'Contrats' && (
              <select className="field max-w-56 text-sm" aria-label="Filtrer par bail" value={filtre}
                onChange={(event) => setFiltre(event.target.value)}>
                <option value="">Tous les baux</option>
                {baux.map((b) => <option key={b.id} value={b.id}>{reference(b.id)}</option>)}
              </select>
            )}
          </div>
          {tab === 'Contrats' ? (
            <div className="space-y-3">
              {!baux.length && <EmptyState title="Aucun bail" description="Crée ton premier bail avec l’identifiant de l’autre partie." icon={<FileText />} />}
              {baux.map((bail) => {
                const locataire = bail.locataireId === subject
                const operations = paiements.filter((p) => p.contratId === bail.id)
                const loyerEnCours = operations.find((p) => p.typePaiement === 'LOYER' && p.statut === 'EN_ATTENTE')
                const depotDu = bail.depotGarantie > 0 && !operations.some((p) =>
                  p.typePaiement === 'DEPOT_GARANTIE' && (p.statut === 'EN_ATTENTE' || p.statut === 'VALIDE'))
                return (
                  <Panel key={bail.id}>
                    <div className="flex flex-wrap justify-between gap-3">
                      <div>
                        <div className="flex items-center gap-2">
                          <h2 className="font-semibold">{reference(bail.id)}</h2>
                          <Pill tone={bail.statut === 'ACTIF' ? 'sage' : 'neutral'}>{statutsBail[bail.statut]}</Pill>
                        </div>
                        <p className="mt-2 text-xs text-ink-soft">{locataire ? 'Locataire' : 'Propriétaire'} · Du {date(bail.dateDebut)} au {date(bail.dateFin)}</p>
                      </div>
                      <div><strong className="text-lg">{montant(bail.loyerMensuel)}</strong> / mois
                        <p className="text-xs text-ink-soft">Dépôt · {montant(bail.depotGarantie)}</p>
                      </div>
                    </div>
                    {(bail.statut === 'BROUILLON' || bail.statut === 'ACTIF') && (
                      <p className="mt-3 text-sm text-ink-soft">
                        Complétez et imprimez le PDF. Le propriétaire et le locataire signent devant l’agent municipal.
                      </p>
                    )}
                    <div className="mt-4 flex flex-wrap gap-2 border-t border-ink/10 pt-4">
                      <button className="btn-ghost btn-sm" onClick={() => setDetail(bail)}>Détails</button>
                      {bail.statut === 'BROUILLON' && (
                        <button className="btn-ink btn-sm" disabled={busy} onClick={() => run(async () => {
                          const updated = await contratsApi.generer(bail.id)
                          setBaux((current) => current.map((b) => b.id === updated.id ? updated : b))
                          toast('PDF prêt. Télécharge-le pour le compléter et l’imprimer.', 'success')
                        })}>Générer le bail PDF</button>
                      )}
                      {bail.urlPdfMinio && (
                        <button className="btn-ghost btn-sm" disabled={busy} onClick={() => run(() => contratsApi.telecharger('contrat', bail.id))}>
                          <Download className="size-4" /> Télécharger le bail PDF
                        </button>
                      )}
                      <button className="btn-ghost btn-sm" onClick={() => showPayments(bail.id)}>Historique</button>
                      {locataire && bail.statut === 'ACTIF' && (
                        <>
                          {depotDu && <button disabled={busy} className="btn-ink btn-sm" onClick={() => initier(bail, 'DEPOT_GARANTIE')}>Payer le dépôt</button>}
                          <button disabled={busy} className="btn-primary btn-sm"
                            onClick={() => loyerEnCours ? setCheckout(loyerEnCours) : initier(bail, 'LOYER')}>
                            {loyerEnCours?.simulationACloturer ? 'Clôturer la simulation du loyer'
                              : loyerEnCours ? 'Reprendre le paiement du loyer' : 'Payer le loyer'}
                          </button>
                        </>
                      )}
                    </div>
                  </Panel>
                )
              })}
            </div>
          ) : !visibles.length ? (
            <EmptyState icon={<Receipt />} title={tab === 'Reçus' ? 'Aucun reçu' : 'Aucun paiement'}
              description="Les reçus sont disponibles après validation du paiement." />
          ) : (
            <Panel padded={false}>
              {visibles.map((p) => (
                <article key={p.id} className="flex flex-wrap items-center gap-4 border-b border-ink/5 p-5 last:border-0">
                  <div className="min-w-40 flex-1">
                    <h3 className="text-sm font-semibold">{types[p.typePaiement]} · {reference(p.contratId)}</h3>
                    <p className="mt-1 break-all text-xs text-ink-soft">{date(p.datePaiement)} · {p.recu?.numeroRecu ?? p.referenceTransaction}</p>
                  </div>
                  <strong className="text-sm">{montant(p.montant)}</strong>
                  <Pill tone={p.statut === 'VALIDE' ? 'sage' : p.statut === 'ECHOUE' ? 'rust' : 'clay'}>
                    {p.modePaiement && 'Test · '}{statutsPaiement[p.statut]}
                  </Pill>
                  {p.recu && <button className="btn-ghost btn-sm" disabled={busy} onClick={() => run(() => contratsApi.telecharger('recu', p.id))}>
                    <Download className="size-4" /> Reçu PDF
                  </button>}
                  {p.statut === 'EN_ATTENTE' && p.payeurId === subject &&
                    <button className="btn-ink btn-sm" onClick={() => setCheckout(p)}>Continuer</button>}
                </article>
              ))}
            </Panel>
          )}
        </>
      )}

      <Modal open={creating} onClose={() => !busy && setCreating(false)} title="Nouveau bail" size="lg">
        <BailForm subject={subject} busy={busy} onSave={(data) => run(async () => {
          const bail = await contratsApi.creer(data)
          setBaux((current) => [bail, ...current])
          setCreating(false)
          setTab('Contrats')
          toast('Brouillon créé.', 'success')
        })} />
      </Modal>
      <Modal open={!!detail} onClose={() => setDetail(null)} title="Détails du bail">
        {detail && <dl className="space-y-3 text-sm">
          {Object.entries({
            Bail: detail.id, Logement: detail.logementId, Locataire: detail.locataireId,
            Propriétaire: detail.proprietaireId, Période: date(detail.dateDebut) + ' – ' + date(detail.dateFin),
            Loyer: montant(detail.loyerMensuel), Dépôt: montant(detail.depotGarantie),
          }).map(([key, value]) => <div key={key}><dt className="field-label">{key}</dt><dd className="break-all">{value}</dd></div>)}
        </dl>}
      </Modal>
      <Modal open={!!checkout} onClose={() => {
        if (!busy) {
          setCheckout(null)
          setCheckoutMessage('')
        }
      }} title={checkout?.urlPaiement ? 'Paiement par carte de test' : 'Paiement'}>
        {checkout && <div className="space-y-4 text-sm">
          <p>{reference(checkout.contratId)} · {types[checkout.typePaiement]}</p>
          <p className="text-3xl font-semibold">{montant(checkout.montant)}</p>
          {checkout.simulationACloturer ? (
            <>
              <p>Cette ancienne simulation bloque un nouveau paiement. Clôture-la pour la marquer comme échouée, sans débit ni reçu.</p>
              <button disabled={busy} className="btn-primary" onClick={() => confirmer(checkout, 'ECHOUE')}>
                Clôturer la simulation
              </button>
            </>
          ) : checkout.modePaiement === 'SIMULATION' ? (
            <>
              <p>Simulation locale gratuite. Aucun débit réel.</p>
              <div className="flex flex-wrap gap-2">
                <button disabled={busy} className="btn-primary" onClick={() => confirmer(checkout, 'VALIDE')}>Simuler un succès</button>
                <button disabled={busy} className="btn-ghost" onClick={() => confirmer(checkout, 'ECHOUE')}>Simuler un refus</button>
              </div>
            </>
          ) : checkout.urlPaiement && (checkout.modePaiement === 'KONNECT' || checkout.modePaiement === 'STRIPE') ? (
            <HostedCheckout url={checkout.urlPaiement} stripeEur={checkout.montantStripeEur}
              busy={busy} onCheck={() => confirmer(checkout)} />
          ) : <p>Confirmation en attente pour {checkout.referenceTransaction}. Actualise l’historique après la confirmation.</p>}
          {checkoutMessage && <p role="status" className="rounded-xl bg-clay-soft p-3">{checkoutMessage}</p>}
        </div>}
      </Modal>
    </>
  )
}
