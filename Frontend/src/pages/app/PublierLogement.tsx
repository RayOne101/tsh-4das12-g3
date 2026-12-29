import { useState, type FormEvent } from 'react'
import { PageHeader, Panel } from '@/components/AppBits'
import { ButtonLink } from '@/components/ButtonLink'
import { ApiError, logementsApi, type MonLogement, type NouveauLogement } from '@/lib/api'

export function PublierLogement() {
  const [annonce, setAnnonce] = useState<MonLogement | null>(null)
  const [envoi, setEnvoi] = useState(false)
  const [erreur, setErreur] = useState('')

  async function publier(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (envoi) return
    const data = new FormData(event.currentTarget)
    const texte = (champ: string) => String(data.get(champ) ?? '').trim()
    setEnvoi(true)
    setErreur('')
    try {
      setAnnonce(await logementsApi.creer({
        title: texte('titre'),
        description: texte('description'),
        address: texte('adresse'),
        city: texte('ville'),
        district: texte('quartier'),
        rent: Number(texte('loyer')),
        deposit: texte('depot') ? Number(texte('depot')) : null,
        furnished: data.has('meuble'),
        bedroomCount: Number(texte('chambres')),
        availableFrom: texte('disponible'),
        type: texte('type') as NouveauLogement['type'],
      }))
    } catch (error) {
      const champs = error instanceof ApiError ? Object.values(error.fields).join(' ') : ''
      setErreur(champs || (error instanceof Error ? error.message : "Impossible d’enregistrer l’annonce."))
    } finally {
      setEnvoi(false)
    }
  }

  return (
    <div className="mx-auto max-w-2xl">
      <PageHeader title={annonce ? 'Annonce envoyée en vérification' : 'Publier un logement'} />
      {annonce ? (
        <Panel>
          <p className="font-semibold">{annonce.title}</p>
          <p className="mt-2 text-sm">Après validation par la modération, les autres membres pourront trouver ton logement et t’envoyer une demande de bail.</p>
          <ButtonLink to="/app/annonces" variant="ink" className="mt-4">Voir mes annonces</ButtonLink>
        </Panel>
      ) : (
        <Panel>
          <form onSubmit={publier} className="space-y-4">
            <fieldset disabled={envoi} className="grid gap-4 sm:grid-cols-2">
              <label className="sm:col-span-2"><span className="field-label">Titre</span>
                <input name="titre" className="field" required maxLength={160} />
              </label>
              <label><span className="field-label">Type de logement</span>
                <select name="type" className="field">
                  <option value="APARTMENT">Appartement</option>
                  <option value="STUDIO">Studio</option>
                  <option value="HOUSE">Maison</option>
                  <option value="OTHER">Autre logement</option>
                </select>
              </label>
              <label><span className="field-label">Nombre de chambres</span>
                <input name="chambres" type="number" min={0} max={30} defaultValue={1} required className="field" />
              </label>
              <label className="sm:col-span-2"><span className="field-label">Description</span>
                <textarea name="description" className="field" rows={3} maxLength={4000} />
              </label>
              <label className="sm:col-span-2"><span className="field-label">Adresse</span>
                <input name="adresse" className="field" required maxLength={300} />
              </label>
              <label><span className="field-label">Ville</span>
                <input name="ville" className="field" required maxLength={100} />
              </label>
              <label><span className="field-label">Quartier</span>
                <input name="quartier" className="field" maxLength={120} />
              </label>
              <label><span className="field-label">Loyer mensuel (DT)</span>
                <input name="loyer" type="number" min={0.01} step={0.001} max={999999999.999} required className="field" />
              </label>
              <label><span className="field-label">Dépôt de garantie (DT)</span>
                <input name="depot" type="number" min={0} step={0.001} max={999999999.999} className="field" />
              </label>
              <label><span className="field-label">Disponible à partir du</span>
                <input name="disponible" type="date" required className="field" />
              </label>
              <label className="flex items-center gap-2 self-end pb-2">
                <input name="meuble" type="checkbox" /> Meublé
              </label>
            </fieldset>
            {erreur && <p role="alert" className="text-sm text-rust">{erreur}</p>}
            <button className="btn-primary" disabled={envoi}>
              {envoi ? 'Envoi en cours…' : 'Envoyer en vérification'}
            </button>
          </form>
        </Panel>
      )}
    </div>
  )
}
