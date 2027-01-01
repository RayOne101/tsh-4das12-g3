/**
 * N'accepte qu'un chemin interne à l'application pour une redirection après
 * connexion (`returnTo`) : pas d'URL absolue, pas de `//hote`, pas de
 * contre-oblique ni de caractère de contrôle, même après décodage.
 */
export function cheminRetourInterne(valeur: string | null | undefined, repli: string): string {
  if (!valeur) return repli
  if (!valeur.startsWith('/') || valeur.startsWith('//') || valeur.includes('\\')) return repli
  if (/[\u0000-\u001f\u007f]/.test(valeur)) return repli
  try {
    const decode = decodeURIComponent(valeur)
    if (!decode.startsWith('/') || decode.startsWith('//') || decode.includes('\\')) return repli
  } catch {
    return repli
  }
  return valeur
}
