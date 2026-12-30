import { useEffect, useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { CreditCard, Download, ExternalLink, FileText, Plus, Receipt, RefreshCw, Wallet } from 'lucide-react'
import { AnnoncesBail, FicheBail } from '@/components/LogementsBail'
import { PageHeader, Panel } from '@/components/AppBits'
import { Modal } from '@/components/Modal'
import { EmptyState, Pill, StatCard } from '@/components/ui'
import { ApiError, contratsApi, type Bail, type NouveauBail, type Paiement } from '@/lib/api'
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
const aujourdhui = () => new Intl.DateTimeFormat('sv-SE', { timeZone: 'Africa/Tunis' }).format(new Date())

// Mêmes bornes que l'API : un mois au moins (dernier jour inclus), cinq ans au plus.
function decaler(iso: string, mois: number, jours = 0) {
  const d = new Date(iso + 'T00:00:00Z')
  if (Number.isNaN(d.getTime())) return undefined
  const jour = d.getUTCDate()
  d.setUTCMonth(d.getUTCMonth() + mois)
  if (d.getUTCDate() !== jour) d.setUTCDate(0)
  d.setUTCDate(d.getUTCDate() + jours)
  return d.toISOString().slice(0, 10)
}

type ErreursBail = { dateDebut?: string, dateFin?: string }

function BailForm({ initialId, busy, onSave }: {
  initialId: string | null
  busy: boolean
  onSave: (data: NouveauBail, signaler: (erreurs: ErreursBail) => void) => void
}) {
  const [id, setId] = useState(initialId)
  const [debut, setDebut] = useState('')
  const [erreurs, setErreurs] = useState<ErreursBail>({})
  if (!id) return <AnnoncesBail choisir={setId} />
  return <div className="space-y-4 text-sm">
    <button disabled={busy} className="link-underline" onClick={() => {
      setId(null)
      setDebut('')
      setErreurs({})
    }}>Choisir un autre logement</button>
    <FicheBail id={id} formulaire={bien => (
      <form className="space-y-4" onSubmit={event => {
        event.preventDefault()
        const fin = String(new FormData(event.currentTarget).get('fin'))
        setErreurs({})
        onSave({
          logementId: bien.id, proprietaireId: bien.proprietaireId,
          loyerMensuel: bien.loyerMensuel, depotGarantie: bien.depotGarantie ?? 0,
          dateDebut: debut, dateFin: fin,
        }, setErreurs)
      }}>
        <p>Le propriétaire recevra ta demande avec ton nom. Après son accord, le PDF reprendra vos noms et téléphones disponibles. Les signatures se font sur papier.</p>
        <div className="grid gap-3 sm:grid-cols-2">
          <label><span className="field-label">Début du bail</span>
            <input className="field" type="date" value={debut} min={aujourdhui()} max="9999-12-31"
              onChange={event => setDebut(event.target.value)} aria-invalid={!!erreurs.dateDebut} required />
            {erreurs.dateDebut && <span role="alert" className="mt-1 block text-rust">{erreurs.dateDebut}</span>}
          </label>
          <label><span className="field-label">Fin du bail</span>
            <input className="field" type="date" name="fin" min={decaler(debut, 1, -1)} max={decaler(debut, 60) ?? '9999-12-31'}
              aria-invalid={!!erreurs.dateFin} required />
            {erreurs.dateFin && <span role="alert" className="mt-1 block text-rust">{erreurs.dateFin}</span>}
          </label>
        </div>
        <p className="text-xs text-ink-soft">Durée du bail : un mois minimum, cinq ans maximum.</p>
        <button className="btn-primary w-full" disabled={busy}>Envoyer au propriétaire</button>
      </form>
    )} />
  </div>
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
        <div className="flex flex-wrap items-center justify-between gap-2">
          <p className="flex items-center gap-2 font-semibold">
            <CreditCard className="size-5 text-sage" /> {provider}
          </p>
          <Pill tone="sage">Mode test — Aucun débit réel</Pill>
        </div>
        {stripe && <div className="mt-3 rounded-xl bg-cream p-3">
          <p className="font-semibold">Montant sur Stripe · {stripeEur.toLocaleString('fr-FR', { style: 'currency', currency: 'EUR' })}</p>
          <p className="text-xs text-ink-soft">Taux fictif de démonstration · 1 € = 3,400 DT</p>
        </div>}
      </div>
      <a className={cn('btn-primary w-full', busy && 'pointer-events-none opacity-50')}
        href={busy ? undefined : url} target={stripe ? '_self' : '_blank'} rel="noreferrer" onClick={() => setAwaitingReturn(!stripe)}>
        Payer par carte sur {provider} <ExternalLink className="size-4" />
      </a>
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
  const logement = params.get('logement')
  function fermerCreation() {
    setCreating(false)
    if (logement) {
      const next = new URLSearchParams(params)
      next.delete('logement')
      setParams(next, { replace: true })
    }
  }
  const [decision, setDecision] = useState<{ bail: Bail, action: 'resilier' | 'cloturer' | 'approuver', label: string } | null>(null)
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
              {!baux.length && <EmptyState title="Aucun bail" description="Choisis un logement dans Nouveau bail pour préparer ton contrat." icon={<FileText />} />}
              {baux.map((bail) => {
                const locataire = bail.locataireId === subject
                const proprietaire = bail.proprietaireId === subject
                const brouillon = bail.statut === 'BROUILLON'
                const expire = bail.dateFin < aujourdhui()
                const operations = paiements.filter((p) => p.contratId === bail.id)
                const loyerEnCours = operations.find((p) => p.typePaiement === 'LOYER' && p.statut === 'EN_ATTENTE')
                const depotDu = bail.depotGarantie > 0 && !operations.some((p) =>
                  p.typePaiement === 'DEPOT_GARANTIE' && (p.statut === 'EN_ATTENTE' || p.statut === 'VALIDE'))
                return (
                  <Panel key={bail.id}>
                    <div className="flex flex-wrap justify-between gap-3">
                      <div>
                        <div className="flex items-center gap-2">
                          <h2 className="font-semibold">{bail.titreLogement || reference(bail.id)}</h2>
                          <Pill tone={bail.statut === 'ACTIF' ? 'sage' : 'neutral'}>{bail.statut === 'RESILIE' && !bail.urlPdfMinio ? 'Demande fermée' : statutsBail[bail.statut]}</Pill>
                        </div>
                        {bail.titreLogement && <p className="mt-2 text-sm">{bail.adresseLogement} · {reference(bail.id)}</p>}
                        <p className="mt-2 text-xs text-ink-soft">{locataire ? 'Locataire' : 'Propriétaire'} · Du {date(bail.dateDebut)} au {date(bail.dateFin)}</p>
                      </div>
                      <div><strong className="text-lg">{montant(bail.loyerMensuel)}</strong> / mois
                        <p className="text-xs text-ink-soft">Dépôt · {montant(bail.depotGarantie)}</p>
                      </div>
                    </div>
                    {(bail.statut === 'BROUILLON' || bail.statut === 'ACTIF') && (
                      <p className="mt-3 text-sm text-ink-soft">
                        {brouillon
                          ? locataire ? 'Demande envoyée. Le PDF et le paiement seront disponibles après accord du propriétaire.'
                            : (bail.nomLocataire || 'Un locataire') + ' souhaite louer ton logement. Vérifie les dates et les montants avant de répondre.'
                          : 'Complétez et imprimez le PDF. Le propriétaire et le locataire signent devant l’agent municipal.'}
                      </p>
                    )}
                    <div className="mt-4 flex flex-wrap gap-2 border-t border-ink/10 pt-4">
                      <button className="btn-ghost btn-sm" onClick={() => setDetail(bail)}>Détails</button>
                      {brouillon && proprietaire && (
                        <button className="btn-ink btn-sm" disabled={busy} onClick={() =>
                          setDecision({ bail, action: 'approuver', label: 'Approuver et générer le PDF' })}>Approuver et générer le PDF</button>
                      )}
                      {brouillon && (
                        <button className="btn-ghost btn-sm" disabled={busy} onClick={() =>
                          setDecision({ bail, action: 'resilier', label: locataire ? 'Retirer la demande' : 'Refuser la demande' })}>
                          {locataire ? 'Retirer la demande' : 'Refuser la demande'}
                        </button>
                      )}
                      {proprietaire && bail.statut === 'ACTIF' && (
                        <button className="btn-ghost btn-sm" disabled={busy} onClick={() =>
                          setDecision({ bail, action: expire ? 'cloturer' : 'resilier', label: expire ? 'Clôturer le bail' : 'Résilier le bail' })}>
                          {expire ? 'Clôturer le bail' : 'Résilier le bail'}
                        </button>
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

      <Modal open={creating || (!!logement && !loading && !error && !stripeReturn)} onClose={() => !busy && fermerCreation()} title="Nouveau bail" size="lg">
        <BailForm key={logement} initialId={logement} busy={busy} onSave={(data, signaler) => run(async () => {
          let bail: Bail
          try {
            bail = await contratsApi.creer(data)
          } catch (err) {
            if (err instanceof ApiError && (err.fields.dateDebut || err.fields.dateFin)) return signaler(err.fields)
            throw err
          }
          setBaux((current) => [bail, ...current])
          fermerCreation()
          setTab('Contrats')
          toast('Demande envoyée au propriétaire.', 'success')
        })} />
      </Modal>
      <Modal open={!!decision} onClose={() => !busy && setDecision(null)} title={decision?.label ?? 'Confirmer'}>
        {decision && <div className="space-y-4 text-sm">
          <p><strong>{decision.bail.titreLogement || reference(decision.bail.id)}</strong><br />
            {decision.bail.nomLocataire} · Du {date(decision.bail.dateDebut)} au {date(decision.bail.dateFin)}</p>
          <p>Loyer mensuel de {montant(decision.bail.loyerMensuel)} · Dépôt de {montant(decision.bail.depotGarantie)}</p>
          <p>{decision.action === 'approuver'
            ? 'Ton accord active le bail sur TSH et ouvre les paiements. Le PDF reprend vos noms et téléphones disponibles. Il reste à le signer sur papier.'
            : decision.bail.statut === 'BROUILLON' ? 'Cette demande sera fermée définitivement.'
              : 'Cette action met fin aux paiements sur TSH. Le PDF et les reçus restent accessibles. Confirme uniquement si la fin du bail est convenue entre vous.'}</p>
          <div className="flex flex-wrap gap-2">
            <button className="btn-ghost" disabled={busy} onClick={() => setDecision(null)}>Annuler</button>
            <button className="btn-primary" disabled={busy} onClick={() => run(async () => {
              const updated = decision.action === 'approuver'
                ? await contratsApi.generer(decision.bail.id)
                : await contratsApi.terminer(decision.bail.id, decision.action)
              setBaux(current => current.map(b => b.id === updated.id ? updated : b))
              setDecision(null)
              toast(updated.statut === 'ACTIF' ? 'Bail approuvé. Le PDF est prêt.' : 'Dossier fermé.', 'success')
            })}>{decision.label}</button>
          </div>
        </div>}
      </Modal>
      <Modal open={!!detail} onClose={() => setDetail(null)} title="Détails du bail">
        {detail && <dl className="space-y-3 text-sm">
          {Object.entries({
            Bail: detail.id, Logement: detail.titreLogement || detail.logementId, Adresse: detail.adresseLogement || 'Non renseignée', Locataire: detail.nomLocataire || detail.locataireId,
            Propriétaire: detail.nomProprietaire || detail.proprietaireId, Période: date(detail.dateDebut) + ' – ' + date(detail.dateFin),
            Loyer: montant(detail.loyerMensuel), Dépôt: montant(detail.depotGarantie),
          }).map(([key, value]) => <div key={key}><dt className="field-label">{key}</dt><dd className="break-all">{value}</dd></div>)}
        </dl>}
      </Modal>
      <Modal open={!!checkout} onClose={() => {
        if (!busy) {
          setCheckout(null)
          setCheckoutMessage('')
        }
      }} title={checkout?.urlPaiement ? 'Paiement par carte' : 'Paiement'}>
        {checkout && <div className="space-y-4 text-sm">
          <p>{reference(checkout.contratId)} · {types[checkout.typePaiement]}</p>
          {baux.filter(b => b.id === checkout.contratId && b.titreLogement).map(b =>
            <p key={b.id}><strong>{b.titreLogement}</strong><br />{b.adresseLogement}</p>)}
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
