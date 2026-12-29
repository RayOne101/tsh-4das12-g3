import { useEffect, useState } from 'react'
import { Loader2 } from 'lucide-react'
import { Modal } from '@/components/Modal'
import { createAnnonceColoc, updateAnnonceColoc, type AnnonceColoc, type TypeAnnonce } from '@/lib/colocation'
import { GOUVERNORATS_TUNISIE } from '@/lib/marketplace'
import { useToast } from '@/lib/toast'

const EMPTY = { titre: '', ville: '', loyer: '', meuble: false, type: 'PROPOSE_LOGEMENT' as TypeAnnonce }

function toForm(annonce: AnnonceColoc | null) {
  if (!annonce) return EMPTY
  return {
    titre: annonce.titre,
    ville: annonce.ville,
    loyer: String(annonce.loyer),
    meuble: Boolean(annonce.meuble),
    type: annonce.typeAnnonce,
  }
}

/** Publication d'une annonce de colocation, ou modification si `annonce` est fournie. */
export function ColocationListingModal({
  open,
  annonce = null,
  onClose,
  onSaved,
}: {
  open: boolean
  annonce?: AnnonceColoc | null
  onClose: () => void
  onSaved: () => void
}) {
  const { toast } = useToast()
  const [form, setForm] = useState(EMPTY)
  const [saving, setSaving] = useState(false)
  const propose = form.type === 'PROPOSE_LOGEMENT'

  useEffect(() => {
    if (open) setForm(toForm(annonce))
  }, [open, annonce])

  const submit = async (event: React.FormEvent) => {
    event.preventDefault()
    setSaving(true)
    try {
      const body = {
        titre: form.titre.trim(),
        ville: form.ville,
        loyer: Number(form.loyer),
        meuble: propose && form.meuble,
        typeAnnonce: form.type,
      }
      if (annonce) await updateAnnonceColoc(annonce.id, body)
      else await createAnnonceColoc(body)
      toast(annonce ? 'Annonce modifiée' : 'Annonce publiée')
      onSaved()
    } catch (error) {
      toast(error instanceof Error ? error.message : "Impossible d'enregistrer l'annonce", 'error')
    } finally {
      setSaving(false)
    }
  }

  return (
    <Modal open={open} onClose={onClose} title={annonce ? "Modifier l'annonce" : 'Publier une annonce'} closeDisabled={saving}>
      <form onSubmit={submit} className="space-y-4">
        <label className="block">
          <span className="field-label">Tu veux *</span>
          <select
            value={form.type}
            onChange={(e) => setForm({ ...form, type: e.target.value as TypeAnnonce })}
            className="field"
          >
            <option value="PROPOSE_LOGEMENT">Proposer une place dans ton logement</option>
            <option value="CHERCHE_LOGEMENT">Trouver un logement à partager</option>
          </select>
        </label>
        <label className="block">
          <span className="field-label">Titre *</span>
          <input
            value={form.titre}
            onChange={(e) => setForm({ ...form, titre: e.target.value })}
            required
            pattern=".*\S.*"
            title="Le titre ne peut pas être vide"
            maxLength={150}
            placeholder={propose ? 'Ex : Chambre dans un S+2 proche ESPRIT' : 'Ex : Étudiante cherche une chambre'}
            className="field"
          />
        </label>
        <div className="grid gap-4 sm:grid-cols-2">
          <label className="block">
            <span className="field-label">Ville *</span>
            <select
              value={form.ville}
              onChange={(e) => setForm({ ...form, ville: e.target.value })}
              required
              className="field"
            >
              <option value="">Choisir une ville</option>
              {form.ville && !GOUVERNORATS_TUNISIE.includes(form.ville) && <option>{form.ville}</option>}
              {GOUVERNORATS_TUNISIE.map((ville) => (
                <option key={ville}>{ville}</option>
              ))}
            </select>
          </label>
          <label className="block">
            <span className="field-label">{propose ? 'Loyer' : 'Budget'} (DT / mois) *</span>
            <input
              type="number"
              min="1"
              step="any"
              value={form.loyer}
              onChange={(e) => setForm({ ...form, loyer: e.target.value })}
              required
              placeholder="Ex : 450"
              className="field"
            />
          </label>
        </div>
        {propose && (
          <label className="flex cursor-pointer items-center gap-2.5 text-[13px]">
            <input
              type="checkbox"
              checked={form.meuble}
              onChange={(e) => setForm({ ...form, meuble: e.target.checked })}
              className="size-4 accent-ink"
            />
            Le logement est meublé
          </label>
        )}
        <button type="submit" disabled={saving} className="btn-primary w-full">
          {saving && <Loader2 className="size-4 animate-spin" />}
          {annonce ? 'Enregistrer' : "Publier l'annonce"}
        </button>
      </form>
    </Modal>
  )
}
