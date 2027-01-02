import { useEffect, useState } from 'react'
import {
  CheckCircle2,
  CreditCard,
  Loader2,
  Lock,
  Smartphone,
  Truck,
  Wallet,
} from 'lucide-react'
import { Modal } from '@/components/Modal'
import {
  ApiError,
  payerAnnonceMeuble,
  type AnnonceMeuble,
  type MethodePaiement,
  type PaiementResponse,
} from '@/lib/api'
import { TND } from '@/lib/data'
import { marketplaceErrorMessage } from '@/lib/marketplace'
import { useToast } from '@/lib/toast'
import { cn } from '@/lib/utils'

interface MarketplaceCheckoutModalProps {
  open: boolean
  annonce: AnnonceMeuble | null
  onClose: () => void
  onPaid: (receipt: PaiementResponse) => void
}

const METHOD_OPTIONS: {
  value: MethodePaiement
  label: string
  hint: string
  icon: React.ElementType
}[] = [
  { value: 'CARTE_BANCAIRE', label: 'Carte bancaire', hint: 'Simulation sécurisée', icon: CreditCard },
  { value: 'D17', label: 'D17 / La Poste', hint: 'Mobile tunisien', icon: Smartphone },
  { value: 'FLOUCI', label: 'Flouci', hint: 'Portefeuille mobile', icon: Wallet },
  { value: 'PAIEMENT_A_LA_LIVRAISON', label: 'À la livraison', hint: 'Réserve le meuble', icon: Truck },
]

export function MarketplaceCheckoutModal({
  open,
  annonce,
  onClose,
  onPaid,
}: MarketplaceCheckoutModalProps) {
  const { toast } = useToast()
  const [methode, setMethode] = useState<MethodePaiement>('CARTE_BANCAIRE')
  const [titulaire, setTitulaire] = useState('')
  const [numero, setNumero] = useState('')
  const [expiration, setExpiration] = useState('')
  const [cvv, setCvv] = useState('')
  const [adresse, setAdresse] = useState('')
  const [paying, setPaying] = useState(false)
  const [receipt, setReceipt] = useState<PaiementResponse | null>(null)

  useEffect(() => {
    if (!open || !annonce) return
    setMethode('CARTE_BANCAIRE')
    setTitulaire('')
    setNumero('')
    setExpiration('')
    setCvv('')
    setAdresse(annonce.ville)
    setReceipt(null)
  }, [open, annonce])

  if (!annonce) return null

  const fillDemoCard = () => {
    setTitulaire('Etudiant TSH')
    setNumero('4242 4242 4242 4242')
    setExpiration('12/28')
    setCvv('123')
  }

  const handlePay = async (e: React.FormEvent) => {
    e.preventDefault()
    if (methode === 'CARTE_BANCAIRE') {
      const digits = numero.replace(/\D/g, '')
      if (!titulaire.trim()) {
        toast('Veuillez saisir le nom du titulaire.', 'error')
        return
      }
      if (digits.length < 12 || digits.length > 19) {
        toast('Numéro de carte invalide (16 chiffres attendus).', 'error')
        return
      }
      if (!/^(0[1-9]|1[0-2])\/\d{2}$/.test(expiration.trim())) {
        toast("Date d'expiration invalide (format MM/AA).", 'error')
        return
      }
      if (!/^\d{3,4}$/.test(cvv.trim())) {
        toast('Code CVV invalide (3 ou 4 chiffres).', 'error')
        return
      }
    }

    setPaying(true)
    try {
      const res = await payerAnnonceMeuble(annonce.id, {
        methode,
        titulaireCarte: methode === 'CARTE_BANCAIRE' ? titulaire.trim() : null,
        numeroCarte: methode === 'CARTE_BANCAIRE' ? numero.trim() : null,
        expirationCarte: methode === 'CARTE_BANCAIRE' ? expiration.trim() : null,
        cvv: methode === 'CARTE_BANCAIRE' ? cvv.trim() : null,
        adresseLivraison: adresse.trim() || annonce.ville,
      })
      setReceipt(res)
      toast('Paiement confirmé !', 'success')
      onPaid(res)
    } catch (err) {
      if (err instanceof ApiError && err.status === 402) {
        toast(
          'Paiement refusé : carte expirée ou numéro invalide (vérification Luhn).',
          'error',
        )
        onPaid({} as PaiementResponse)
      } else {
        toast(
          marketplaceErrorMessage(err, 'Erreur lors du paiement.'),
          'error',
        )
      }
    } finally {
      setPaying(false)
    }
  }

  return (
    <Modal
      open={open}
      onClose={onClose}
      title={receipt ? 'Paiement confirmé' : 'Paiement sécurisé (simulé TSH)'}
      size="lg"
    >
      {receipt ? (
        <div className="space-y-4">
          <div className="flex items-center gap-3 rounded-2xl bg-sage-soft/70 p-4 text-sage">
            <CheckCircle2 className="size-7 shrink-0" />
            <div>
              <p className="text-[14px] font-semibold">
                {receipt.statut === 'PAYE'
                  ? 'Achat payé avec succès !'
                  : 'Meuble réservé (paiement à la livraison)'}
              </p>
              <p className="text-[12px]">
                Référence : <strong className="font-mono">{receipt.referenceTransaction}</strong>
              </p>
            </div>
          </div>

          <div className="rounded-2xl border border-ink/[0.08] bg-white p-4 text-[12.5px] space-y-2">
            <div className="flex justify-between">
              <span className="text-ink-soft">Article</span>
              <span className="font-semibold text-ink">{receipt.annonceTitre}</span>
            </div>
            <div className="flex justify-between">
              <span className="text-ink-soft">Vendeur</span>
              <span className="font-medium text-ink">{receipt.vendeurNom}</span>
            </div>
            <div className="flex justify-between">
              <span className="text-ink-soft">Méthode</span>
              <span className="font-medium text-ink">
                {METHOD_OPTIONS.find((m) => m.value === receipt.methode)?.label ?? receipt.methode}
                {receipt.carteMasquee ? ` (${receipt.carteMasquee})` : ''}
              </span>
            </div>
            <div className="flex justify-between">
              <span className="text-ink-soft">Adresse / Gouvernorat</span>
              <span className="font-medium text-ink">{receipt.adresseLivraison}</span>
            </div>
            <div className="flex justify-between border-t border-ink/[0.06] pt-2 text-[14px]">
              <span className="font-semibold text-ink">Total</span>
              <span className="font-bold text-clay-deep">{TND(Number(receipt.montant))}</span>
            </div>
          </div>

          <div className="flex justify-end">
            <button type="button" onClick={onClose} className="btn-primary">
              Fermer
            </button>
          </div>
        </div>
      ) : (
        <form onSubmit={handlePay} className="space-y-4">
          <div className="flex items-center justify-between rounded-2xl border border-ink/[0.08] bg-white p-3.5">
            <div>
              <p className="text-[11px] font-semibold uppercase tracking-wider text-ink-soft">
                Récapitulatif
              </p>
              <p className="text-[14px] font-semibold text-ink">{annonce.titre}</p>
              <p className="text-[11.5px] text-ink-soft">
                Vendeur : {annonce.vendeurNom} · {annonce.ville}
              </p>
            </div>
            <p className="text-[22px] font-bold tracking-tight text-clay-deep">
              {TND(Number(annonce.prix))}
            </p>
          </div>

          <div>
            <label className="field-label">Mode de paiement (sans Stripe · simulation)</label>
            <div className="grid gap-2 sm:grid-cols-2">
              {METHOD_OPTIONS.map((opt) => {
                const Icon = opt.icon
                const active = methode === opt.value
                return (
                  <button
                    key={opt.value}
                    type="button"
                    onClick={() => setMethode(opt.value)}
                    className={cn(
                      'flex items-center gap-2.5 rounded-2xl border p-3 text-left transition',
                      active
                        ? 'border-clay bg-clay-soft/50 text-ink'
                        : 'border-ink/10 bg-white text-ink-soft hover:border-ink/25',
                    )}
                  >
                    <Icon className={cn('size-4 shrink-0', active && 'text-clay-deep')} />
                    <div>
                      <p className="text-[12.5px] font-semibold text-ink">{opt.label}</p>
                      <p className="text-[10.5px] text-ink-soft">{opt.hint}</p>
                    </div>
                  </button>
                )
              })}
            </div>
          </div>

          {methode === 'CARTE_BANCAIRE' && (
            <div className="space-y-3 rounded-2xl border border-ink/[0.08] bg-white p-4">
              <div className="flex items-center justify-between">
                <span className="inline-flex items-center gap-1.5 text-[11.5px] font-semibold text-ink">
                  <Lock className="size-3.5 text-sage" />
                  Carte bancaire simulée (aucun débit réel)
                </span>
                <button
                  type="button"
                  onClick={fillDemoCard}
                  className="text-[11px] font-semibold text-clay-deep hover:underline"
                >
                  Remplir carte test
                </button>
              </div>
              <div>
                <label className="field-label">Titulaire de la carte *</label>
                <input
                  value={titulaire}
                  onChange={(e) => setTitulaire(e.target.value)}
                  placeholder="Nom et prénom"
                  className="field"
                />
              </div>
              <div>
                <label className="field-label">Numéro de carte *</label>
                <input
                  value={numero}
                  onChange={(e) => setNumero(e.target.value)}
                  placeholder="4242 4242 4242 4242"
                  maxLength={23}
                  className="field font-mono"
                />
              </div>
              <div className="grid grid-cols-2 gap-3">
                <div>
                  <label className="field-label">Expiration (MM/AA) *</label>
                  <input
                    value={expiration}
                    onChange={(e) => setExpiration(e.target.value)}
                    placeholder="12/28"
                    maxLength={5}
                    className="field font-mono"
                  />
                </div>
                <div>
                  <label className="field-label">CVV *</label>
                  <input
                    value={cvv}
                    onChange={(e) => setCvv(e.target.value)}
                    placeholder="123"
                    maxLength={4}
                    className="field font-mono"
                  />
                </div>
              </div>
            </div>
          )}

          <div>
            <label className="field-label">Lieu de remise / Adresse de livraison</label>
            <input
              value={adresse}
              onChange={(e) => setAdresse(e.target.value)}
              maxLength={250}
              placeholder="Ex : Campus El Manar, Tunis"
              className="field"
            />
          </div>

          <div className="flex items-center justify-end gap-3 pt-1">
            <button
              type="button"
              onClick={onClose}
              disabled={paying}
              className="rounded-xl border border-ink/10 px-4 py-2.5 text-[12.5px] font-semibold text-ink-soft transition hover:border-ink/25 hover:text-ink"
            >
              Annuler
            </button>
            <button type="submit" disabled={paying} className="btn-primary">
              {paying ? <Loader2 className="size-4 animate-spin" /> : <Lock className="size-4" />}
              {methode === 'PAIEMENT_A_LA_LIVRAISON'
                ? 'Confirmer la réservation'
                : `Payer ${TND(Number(annonce.prix))}`}
            </button>
          </div>
        </form>
      )}
    </Modal>
  )
}
