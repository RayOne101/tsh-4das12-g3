import type { LogementBail } from '@/lib/api'

/** Mêmes limites que le backend Housing (HousingService, MediaStorageService). */
export const MAX_IMAGES = 6
export const TAILLE_MAX_IMAGE = 5 * 1024 * 1024
export const TYPES_IMAGES = ['image/jpeg', 'image/png', 'image/webp']

export interface ValeursChampsLogement {
  titre: string
  type: LogementBail['typeLogement']
  chambres: string
  description: string
  adresse: string
  ville: string
  quartier: string
  loyer: string
  depot: string
  disponible: string
  meuble: boolean
}

export type ChampLogement = keyof ValeursChampsLogement

export const CHAMPS_LOGEMENT_INITIAUX: ValeursChampsLogement = {
  titre: '',
  type: 'APARTMENT',
  chambres: '1',
  description: '',
  adresse: '',
  ville: '',
  quartier: '',
  loyer: '',
  depot: '',
  disponible: '',
  meuble: false,
}

type ChangeHandler = <K extends ChampLogement>(
  champ: K,
  valeur: ValeursChampsLogement[K],
) => void

/** Champs texte du logement, partagés entre la création et la modification réelle. */
export function ChampsLogement({
  valeurs,
  onChange,
  disabled = false,
}: {
  valeurs: ValeursChampsLogement
  onChange: ChangeHandler
  disabled?: boolean
}) {
  return (
    <fieldset disabled={disabled} className="grid gap-4 sm:grid-cols-2">
      <label className="sm:col-span-2">
        <span className="field-label">Titre</span>
        <input
          name="titre"
          className="field"
          required
          maxLength={160}
          value={valeurs.titre}
          onChange={(event) => onChange('titre', event.target.value)}
        />
      </label>
      <label>
        <span className="field-label">Type de logement</span>
        <select
          name="type"
          className="field"
          value={valeurs.type}
          onChange={(event) => onChange('type', event.target.value as ValeursChampsLogement['type'])}
        >
          <option value="APARTMENT">Appartement</option>
          <option value="STUDIO">Studio</option>
          <option value="HOUSE">Maison</option>
          <option value="OTHER">Autre logement</option>
        </select>
      </label>
      <label>
        <span className="field-label">Nombre de chambres</span>
        <input
          name="chambres"
          type="number"
          min={0}
          max={30}
          required
          className="field"
          value={valeurs.chambres}
          onChange={(event) => onChange('chambres', event.target.value)}
        />
      </label>
      <label className="sm:col-span-2">
        <span className="field-label">Description</span>
        <textarea
          name="description"
          className="field"
          rows={3}
          maxLength={4000}
          value={valeurs.description}
          onChange={(event) => onChange('description', event.target.value)}
        />
      </label>
      <label className="sm:col-span-2">
        <span className="field-label">Adresse</span>
        <input
          name="adresse"
          className="field"
          required
          maxLength={300}
          value={valeurs.adresse}
          onChange={(event) => onChange('adresse', event.target.value)}
        />
      </label>
      <label>
        <span className="field-label">Ville</span>
        <input
          name="ville"
          className="field"
          required
          maxLength={100}
          value={valeurs.ville}
          onChange={(event) => onChange('ville', event.target.value)}
        />
      </label>
      <label>
        <span className="field-label">Quartier</span>
        <input
          name="quartier"
          className="field"
          maxLength={120}
          value={valeurs.quartier}
          onChange={(event) => onChange('quartier', event.target.value)}
        />
      </label>
      <label>
        <span className="field-label">Loyer mensuel (DT)</span>
        <input
          name="loyer"
          type="number"
          min={0.01}
          step={0.001}
          max={999999999.999}
          required
          className="field"
          value={valeurs.loyer}
          onChange={(event) => onChange('loyer', event.target.value)}
        />
      </label>
      <label>
        <span className="field-label">Dépôt de garantie (DT)</span>
        <input
          name="depot"
          type="number"
          min={0}
          step={0.001}
          max={999999999.999}
          className="field"
          value={valeurs.depot}
          onChange={(event) => onChange('depot', event.target.value)}
        />
      </label>
      <label>
        <span className="field-label">Disponible à partir du</span>
        <input
          name="disponible"
          type="date"
          required
          className="field"
          value={valeurs.disponible}
          onChange={(event) => onChange('disponible', event.target.value)}
        />
      </label>
      <label className="flex items-center gap-2 self-end pb-2">
        <input
          name="meuble"
          type="checkbox"
          checked={valeurs.meuble}
          onChange={(event) => onChange('meuble', event.target.checked)}
        />{' '}
        Meublé
      </label>
    </fieldset>
  )
}
