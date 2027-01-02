import { useEffect, useRef, useState } from 'react'
import { Camera, Loader2, Upload, X } from 'lucide-react'
import { Modal } from '@/components/Modal'
import {
  createAnnonceMeubleWithPhoto,
  updateAnnonceMeuble,
  uploadAnnonceMeublePhoto,
  type AnnonceMeuble,
  type AnnonceMeublePayload,
  type CategorieMeuble,
  type EtatMeuble,
  type TypeOffre,
} from '@/lib/api'
import {
  CATEGORIE_OPTIONS,
  ETAT_OPTIONS,
  GOUVERNORATS_TUNISIE,
  TYPE_OFFRE_OPTIONS,
  marketplaceErrorMessage,
  normalizePhotoUrl,
} from '@/lib/marketplace'
import { useToast } from '@/lib/toast'

interface MarketplaceFormModalProps {
  open: boolean
  initial?: AnnonceMeuble | null
  onClose: () => void
  onSaved: (saved: AnnonceMeuble, isEdit: boolean) => void
}

const EMPTY_FORM: AnnonceMeublePayload = {
  titre: '',
  description: '',
  categorie: 'SALON',
  typeOffre: 'VENTE',
  echangeContre: '',
  etat: 'TRES_BON_ETAT',
  prix: 0,
  ville: '',
}

const ALLOWED_IMAGE_TYPES = ['image/jpeg', 'image/jpg', 'image/png', 'image/webp']
const ALLOWED_IMAGE_EXT = /\.(jpe?g|png|webp)$/i
const MAX_IMAGE_BYTES = 2 * 1024 * 1024

export function MarketplaceFormModal({
  open,
  initial,
  onClose,
  onSaved,
}: MarketplaceFormModalProps) {
  const { toast } = useToast()
  const isEdit = Boolean(initial)
  const fileInputRef = useRef<HTMLInputElement>(null)
  const [form, setForm] = useState<AnnonceMeublePayload>(EMPTY_FORM)
  const [prixInput, setPrixInput] = useState('')
  const [photoFile, setPhotoFile] = useState<File | null>(null)
  const [previewUrl, setPreviewUrl] = useState<string | null>(null)
  const [saving, setSaving] = useState(false)

  useEffect(() => {
    if (!open) return
    setPhotoFile(null)
    if (initial) {
      setForm({
        titre: initial.titre,
        description: initial.description ?? '',
        categorie: initial.categorie,
        typeOffre: initial.typeOffre,
        echangeContre: initial.echangeContre ?? '',
        etat: initial.etat,
        prix: Number(initial.prix),
        ville: initial.ville,
      })
      setPrixInput(String(Number(initial.prix)))
      setPreviewUrl(normalizePhotoUrl(initial.photoUrl) || null)
    } else {
      setForm(EMPTY_FORM)
      setPrixInput('')
      setPreviewUrl(null)
    }
  }, [open, initial])

  useEffect(() => {
    if (!photoFile) return
    const url = URL.createObjectURL(photoFile)
    setPreviewUrl(url)
    return () => URL.revokeObjectURL(url)
  }, [photoFile])

  const handleFileChange = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0]
    e.target.value = ''
    if (!file) return
    const mimeOk = ALLOWED_IMAGE_TYPES.includes(file.type.toLowerCase())
    const extOk = (!file.type || file.type === 'application/octet-stream') && ALLOWED_IMAGE_EXT.test(file.name)
    if (!mimeOk && !extOk) {
      toast('Format non supporté (JPEG, PNG ou WebP uniquement)', 'error')
      return
    }
    if (file.size > MAX_IMAGE_BYTES) {
      toast('Image trop lourde (2 Mo maximum)', 'error')
      return
    }
    setPhotoFile(file)
  }

  const clearSelectedFile = () => {
    setPhotoFile(null)
    setPreviewUrl(normalizePhotoUrl(initial?.photoUrl) || null)
  }

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault()
    if (saving) return

    const hasPhoto = isEdit || Boolean(photoFile)
    if (!hasPhoto) {
      toast('La photo du meuble est obligatoire.', 'error')
      return
    }

    if (!form.titre.trim()) {
      toast('Le titre est obligatoire.', 'error')
      return
    }
    if (!form.ville.trim()) {
      toast('Veuillez choisir un gouvernorat.', 'error')
      return
    }
    if (form.typeOffre === 'ECHANGE' && !form.echangeContre?.trim()) {
      toast('Précisez contre quel objet vous souhaitez faire un échange.', 'error')
      return
    }

    const normalizedPrix = prixInput.trim().replace(',', '.')
    const parsedPrix =
      form.typeOffre === 'DON'
        ? 0
        : form.typeOffre === 'ECHANGE' && normalizedPrix === ''
          ? 0
          : Number(normalizedPrix)

    if (
      form.typeOffre === 'VENTE' &&
      (normalizedPrix === '' || Number.isNaN(parsedPrix) || parsedPrix < 0)
    ) {
      toast('Veuillez saisir un prix valide (0 ou plus).', 'error')
      return
    }
    if (form.typeOffre === 'ECHANGE' && (Number.isNaN(parsedPrix) || parsedPrix < 0)) {
      toast('La valeur estimée doit être positive ou nulle.', 'error')
      return
    }

    const payload: AnnonceMeublePayload = {
      ...form,
      titre: form.titre.trim(),
      description: form.description?.trim() ? form.description.trim() : null,
      echangeContre:
        form.typeOffre === 'ECHANGE' && form.echangeContre?.trim()
          ? form.echangeContre.trim()
          : null,
      ville: form.ville.trim(),
      prix: parsedPrix,
    }

    setSaving(true)
    try {
      let saved: AnnonceMeuble
      if (initial) {
        saved = await updateAnnonceMeuble(initial.id, payload)
        if (photoFile) {
          saved = await uploadAnnonceMeublePhoto(saved.id, photoFile)
        }
      } else {
        saved = await createAnnonceMeubleWithPhoto(payload, photoFile!)
      }

      toast(
        initial ? 'Annonce modifiée avec succès' : 'Annonce publiée avec succès',
        'success',
      )
      onSaved(saved, Boolean(initial))
      onClose()
    } catch (err) {
      toast(
        marketplaceErrorMessage(err, "Impossible d'enregistrer l'annonce."),
        'error',
      )
    } finally {
      setSaving(false)
    }
  }

  const governorateOptions =
    form.ville && !GOUVERNORATS_TUNISIE.includes(form.ville)
      ? [form.ville, ...GOUVERNORATS_TUNISIE]
      : GOUVERNORATS_TUNISIE

  return (
    <Modal
      open={open}
      onClose={onClose}
      title={isEdit ? 'Modifier mon annonce' : 'Publier une annonce de meuble'}
      size="lg"
    >
      <form onSubmit={handleSubmit} className="space-y-4">
        <div>
          <label className="field-label">
            Photo du meuble * (JPEG, PNG ou WebP · max 2 Mo)
          </label>
          <input
            ref={fileInputRef}
            type="file"
            accept="image/jpeg,image/png,image/webp"
            onChange={handleFileChange}
            className="hidden"
          />
          <div className="flex flex-wrap items-center gap-4 rounded-2xl border border-dashed border-ink/15 bg-white p-3.5">
            {previewUrl ? (
              <div className="relative size-20 shrink-0 overflow-hidden rounded-xl bg-cream">
                <img
                  src={previewUrl}
                  alt="Aperçu du meuble"
                  className="size-full object-cover"
                />
                {photoFile && (
                  <button
                    type="button"
                    onClick={clearSelectedFile}
                    title="Retirer cette photo"
                    className="absolute right-1 top-1 grid size-5 place-items-center rounded-full bg-ink/80 text-white hover:bg-ink"
                  >
                    <X className="size-3" />
                  </button>
                )}
              </div>
            ) : (
              <div className="grid size-20 shrink-0 place-items-center rounded-xl bg-cream text-ink-soft">
                <Camera className="size-6" />
              </div>
            )}
            <div className="min-w-[12rem] flex-1">
              <p className="text-[12.5px] font-medium text-ink">
                {photoFile
                  ? photoFile.name
                  : previewUrl
                    ? 'Photo actuelle enregistrée sur MinIO'
                    : 'Photo obligatoire pour publier votre annonce'}
              </p>
              <p className="mt-0.5 text-[11px] text-ink-soft">
                Formats acceptés : JPG, PNG, WebP (2 Mo max).
              </p>
              <button
                type="button"
                onClick={() => fileInputRef.current?.click()}
                className="mt-2 inline-flex items-center gap-1.5 rounded-xl border border-ink/15 bg-cream px-3 py-1.5 text-[11.5px] font-semibold text-ink transition hover:border-ink/30"
              >
                <Upload className="size-3.5" />
                {previewUrl ? 'Changer la photo' : 'Choisir une image *'}
              </button>
            </div>
          </div>
        </div>

        <div>
          <label className="field-label">Titre *</label>
          <input
            value={form.titre}
            onChange={(e) => setForm((f) => ({ ...f, titre: e.target.value }))}
            maxLength={150}
            required
            placeholder="Ex : Lit 1 place en bois"
            className="field"
          />
        </div>

        <div className="grid gap-4 sm:grid-cols-3">
          <div>
            <label className="field-label">Catégorie *</label>
            <select
              value={form.categorie}
              onChange={(e) =>
                setForm((f) => ({ ...f, categorie: e.target.value as CategorieMeuble }))
              }
              className="field"
            >
              {CATEGORIE_OPTIONS.map((opt) => (
                <option key={opt.value} value={opt.value}>
                  {opt.label}
                </option>
              ))}
            </select>
          </div>

          <div>
            <label className="field-label">Type d'offre *</label>
            <select
              value={form.typeOffre}
              onChange={(e) => {
                const typeOffre = e.target.value as TypeOffre
                setForm((f) => ({
                  ...f,
                  typeOffre,
                  echangeContre: typeOffre === 'ECHANGE' ? f.echangeContre : '',
                  prix: typeOffre === 'DON' ? 0 : f.prix,
                }))
                if (typeOffre === 'DON') setPrixInput('0')
                else if (prixInput === '0' && !isEdit) setPrixInput('')
              }}
              className="field"
            >
              {TYPE_OFFRE_OPTIONS.map((opt) => (
                <option key={opt.value} value={opt.value}>
                  {opt.label}
                </option>
              ))}
            </select>
          </div>

          <div>
            <label className="field-label">État *</label>
            <select
              value={form.etat}
              onChange={(e) =>
                setForm((f) => ({ ...f, etat: e.target.value as EtatMeuble }))
              }
              className="field"
            >
              {ETAT_OPTIONS.map((opt) => (
                <option key={opt.value} value={opt.value}>
                  {opt.label}
                </option>
              ))}
            </select>
          </div>
        </div>

        {form.typeOffre === 'ECHANGE' && (
          <div>
            <label className="field-label">Objet souhaité en échange *</label>
            <input
              value={form.echangeContre ?? ''}
              onChange={(e) =>
                setForm((f) => ({ ...f, echangeContre: e.target.value }))
              }
              maxLength={250}
              required
              placeholder="Ex : J'ai un lit, je veux l'échanger contre une table de bureau"
              className="field"
            />
          </div>
        )}

        <div className="grid gap-4 sm:grid-cols-2">
          <div>
            <label className="field-label">
              {form.typeOffre === 'ECHANGE'
                ? 'Valeur estimée (DT, optionnel)'
                : 'Prix (DT) *'}
            </label>
            <input
              type="number"
              min={0}
              step="any"
              required={form.typeOffre === 'VENTE'}
              disabled={form.typeOffre === 'DON'}
              placeholder={form.typeOffre === 'ECHANGE' ? '0 (optionnel)' : 'Ex : 250'}
              value={form.typeOffre === 'DON' ? '0' : prixInput}
              onKeyDown={(e) => {
                if (e.key === '-' || e.key === 'e' || e.key === 'E' || e.key === '+') {
                  e.preventDefault()
                }
              }}
              onChange={(e) => {
                const val = e.target.value
                if (val === '' || Number(val) >= 0) {
                  setPrixInput(val)
                }
              }}
              className="field disabled:opacity-60"
            />
          </div>

          <div>
            <label className="field-label">Gouvernorat *</label>
            <select
              value={form.ville}
              onChange={(e) => setForm((f) => ({ ...f, ville: e.target.value }))}
              required
              className="field"
            >
              <option value="">Choisir un gouvernorat...</option>
              {governorateOptions.map((gov) => (
                <option key={gov} value={gov}>
                  {gov}
                </option>
              ))}
            </select>
          </div>
        </div>

        <div>
          <label className="field-label">Description</label>
          <textarea
            rows={4}
            maxLength={2000}
            value={form.description ?? ''}
            onChange={(e) => setForm((f) => ({ ...f, description: e.target.value }))}
            placeholder="Dimensions, état, disponibilité, remise en main propre..."
            className="field resize-y"
          />
        </div>

        <div className="flex items-center justify-end gap-3 pt-2">
          <button
            type="button"
            onClick={onClose}
            disabled={saving}
            className="rounded-xl border border-ink/10 px-4 py-2.5 text-[12.5px] font-semibold text-ink-soft transition hover:border-ink/25 hover:text-ink"
          >
            Annuler
          </button>
          <button type="submit" disabled={saving} className="btn-primary">
            {saving && <Loader2 className="size-4 animate-spin" />}
            {isEdit ? 'Enregistrer' : 'Publier'}
          </button>
        </div>
      </form>
    </Modal>
  )
}
