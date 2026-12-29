import { useEffect, useState } from 'react'
import { Loader2 } from 'lucide-react'
import { Modal } from '@/components/Modal'
import { saveProfilColoc, type Ambiance, type ProfilColoc, type RythmeVie } from '@/lib/colocation'
import { GOUVERNORATS_TUNISIE } from '@/lib/marketplace'
import { useToast } from '@/lib/toast'

const EMPTY = { ville: '', budget: '', etablissement: '', fumeur: '', animaux: '', rythme: '', ambiance: '' }

function toForm(profil: ProfilColoc | null) {
  if (!profil) return EMPTY
  const ouiNon = (value: boolean | null) => (value === null ? '' : value ? 'oui' : 'non')
  return {
    ville: profil.ville,
    budget: String(profil.budgetMax),
    etablissement: profil.etablissement ?? '',
    fumeur: ouiNon(profil.fumeur),
    animaux: ouiNon(profil.animauxAcceptes),
    rythme: profil.rythmeVie ?? '',
    ambiance: profil.ambiance ?? '',
  }
}

/** Critères de colocation de l'utilisateur, utilisés par le matching. */
export function ColocationProfileModal({
  open,
  profil,
  onClose,
  onSaved,
}: {
  open: boolean
  profil: ProfilColoc | null
  onClose: () => void
  onSaved: (profil: ProfilColoc) => void
}) {
  const { toast } = useToast()
  const [form, setForm] = useState(EMPTY)
  const [saving, setSaving] = useState(false)

  useEffect(() => {
    if (open) setForm(toForm(profil))
  }, [open, profil])

  const set = (field: keyof typeof EMPTY) => (event: { target: { value: string } }) =>
    setForm((current) => ({ ...current, [field]: event.target.value }))

  const submit = async (event: React.FormEvent) => {
    event.preventDefault()
    const ouiNon = (value: string) => (value === '' ? null : value === 'oui')
    setSaving(true)
    try {
      const saved = await saveProfilColoc({
        ville: form.ville,
        budgetMax: Number(form.budget),
        etablissement: form.etablissement.trim() || null,
        fumeur: ouiNon(form.fumeur),
        animauxAcceptes: ouiNon(form.animaux),
        rythmeVie: (form.rythme || null) as RythmeVie | null,
        ambiance: (form.ambiance || null) as Ambiance | null,
      })
      toast('Critères enregistrés')
      onSaved(saved)
    } catch (error) {
      toast(error instanceof Error ? error.message : "Impossible d'enregistrer tes critères", 'error')
    } finally {
      setSaving(false)
    }
  }

  return (
    <Modal open={open} onClose={onClose} title="Mes critères de colocation" size="lg" closeDisabled={saving}>
      <form onSubmit={submit} className="space-y-4">
        <div className="grid gap-4 sm:grid-cols-2">
          <label className="block">
            <span className="field-label">Ville recherchée *</span>
            <select value={form.ville} onChange={set('ville')} required className="field">
              <option value="">Choisir une ville</option>
              {form.ville && !GOUVERNORATS_TUNISIE.includes(form.ville) && <option>{form.ville}</option>}
              {GOUVERNORATS_TUNISIE.map((ville) => (
                <option key={ville}>{ville}</option>
              ))}
            </select>
          </label>
          <label className="block">
            <span className="field-label">Budget maximum (DT / mois) *</span>
            <input
              type="number"
              min="1"
              step="any"
              value={form.budget}
              onChange={set('budget')}
              required
              placeholder="Ex : 450"
              className="field"
            />
          </label>
        </div>
        <label className="block">
          <span className="field-label">Établissement</span>
          <input
            value={form.etablissement}
            onChange={set('etablissement')}
            maxLength={150}
            placeholder="Ex : ESPRIT"
            className="field"
          />
        </label>
        <div className="grid gap-4 sm:grid-cols-2">
          <Choice label="Tu fumes ?" value={form.fumeur} onChange={set('fumeur')}
            options={[['non', 'Non'], ['oui', 'Oui']]} />
          <Choice label="Tu acceptes les animaux ?" value={form.animaux} onChange={set('animaux')}
            options={[['oui', 'Oui'], ['non', 'Non']]} />
          <Choice label="Ton rythme" value={form.rythme} onChange={set('rythme')}
            options={[['LEVE_TOT', 'Lève-tôt'], ['COUCHE_TARD', 'Couche-tard'], ['FLEXIBLE', 'Flexible']]} />
          <Choice label="Ambiance souhaitée" value={form.ambiance} onChange={set('ambiance')}
            options={[['CALME', 'Calme'], ['SOCIABLE', 'Sociable'], ['FLEXIBLE', 'Flexible']]} />
        </div>
        <p className="text-[12px] leading-relaxed text-ink-soft">
          Ces réponses servent seulement à calculer ta compatibilité. Les autres membres ne les voient pas.
        </p>
        <button type="submit" disabled={saving} className="btn-primary w-full">
          {saving && <Loader2 className="size-4 animate-spin" />}
          Enregistrer mes critères
        </button>
      </form>
    </Modal>
  )
}

function Choice({
  label,
  value,
  onChange,
  options,
}: {
  label: string
  value: string
  onChange: (event: { target: { value: string } }) => void
  options: [string, string][]
}) {
  return (
    <label className="block">
      <span className="field-label">{label}</span>
      <select value={value} onChange={onChange} className="field">
        <option value="">Non précisé</option>
        {options.map(([key, text]) => (
          <option key={key} value={key}>{text}</option>
        ))}
      </select>
    </label>
  )
}
