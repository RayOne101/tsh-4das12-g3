/**
 * Connexion Keycloak depuis les formulaires TSH (sans redirection).
 *
 * Les identifiants saisis dans l'application sont envoyes au realm avec le grant
 * `password` ; Keycloak verifie le compte et renvoie les jetons (acces, refresh,
 * id). Les clients sont publics : aucun secret n'est embarque dans le navigateur.
 *
 * Deux clients sont utilises :
 *  - `tsh-web`       : application etudiante ;
 *  - `tsh-admin-web` : console d'administration.
 */

const rawKeycloakUrl = (import.meta.env.VITE_KEYCLOAK_URL ?? '').trim()
export const KEYCLOAK_URL = (
  rawKeycloakUrl === 'auto' && typeof window !== 'undefined'
    ? window.location.origin
    : rawKeycloakUrl
).replace(/\/$/, '')
const REALM = import.meta.env.VITE_KEYCLOAK_REALM ?? 'tsh'

export const AUTH_ENABLED = Boolean(KEYCLOAK_URL)

const CLIENT_IDS = {
  student: import.meta.env.VITE_KEYCLOAK_CLIENT_ID ?? 'tsh-web',
  admin: import.meta.env.VITE_KEYCLOAK_ADMIN_CLIENT_ID ?? 'tsh-admin-web',
} as const

export type AuthTarget = keyof typeof CLIENT_IDS

const TOKENS_KEY = 'tsh.oidc.tokens'

export interface Claims {
  sub: string
  name?: string
  given_name?: string
  family_name?: string
  preferred_username?: string
  email?: string
  picture?: string
  realm_access?: { roles?: string[] }
}

export interface Tokens {
  accessToken: string
  idToken: string | null
  refreshToken: string | null
  /** Timestamp (ms) d'expiration du jeton d'acces. */
  expiresAt: number
  claims: Claims
  /** Client Keycloak qui a ouvert la session, utile pour le refresh. */
  target: AuthTarget
}

interface TokenResponse {
  access_token: string
  id_token?: string
  refresh_token?: string
  expires_in?: number
}

export class OidcTokenError extends Error {
  constructor(
    message: string,
    readonly status: number,
    readonly code?: string,
  ) {
    super(message)
    this.name = 'OidcTokenError'
  }
}

export function signInErrorMessage(error: unknown) {
  if (error instanceof OidcTokenError) {
    if (
      error.status === 403 ||
      error.code === 'invalid_client' ||
      error.code === 'unauthorized_client'
    ) {
      return "La configuration du client d'authentification est incorrecte. Contacte l'équipe technique."
    }
    if (error.status >= 500 || error.code === 'temporarily_unavailable') {
      return "Le service d'authentification est temporairement indisponible. Réessaie plus tard."
    }
    return 'E-mail ou mot de passe incorrect.'
  }

  if (error instanceof Error && /failed to fetch|networkerror|fetch/i.test(error.message)) {
    return "Le service d'authentification est injoignable. Réessaie plus tard."
  }
  return 'E-mail ou mot de passe incorrect.'
}

function endpoint(path: string) {
  return `${KEYCLOAK_URL}/realms/${REALM}/protocol/openid-connect${path}`
}

export function decodeClaims(accessToken: string): Claims {
  try {
    const payload = accessToken.split('.')[1]
    const base64 = payload.replace(/-/g, '+').replace(/_/g, '/')
    const padded = base64.padEnd(base64.length + ((4 - (base64.length % 4)) % 4), '=')
    const bytes = Uint8Array.from(atob(padded), (c) => c.charCodeAt(0))
    const json = new TextDecoder().decode(bytes)
    return JSON.parse(json) as Claims
  } catch {
    return { sub: '' }
  }
}

function tokensFrom(response: TokenResponse, target: AuthTarget, previous?: Tokens): Tokens {
  return {
    accessToken: response.access_token,
    // Le refresh ne renvoie pas toujours un id_token : on garde celui de la session.
    idToken: response.id_token ?? previous?.idToken ?? null,
    refreshToken: response.refresh_token ?? previous?.refreshToken ?? null,
    expiresAt: Date.now() + (response.expires_in ?? 300) * 1000,
    claims: decodeClaims(response.access_token),
    target,
  }
}

export function rolesOf(tokens: Tokens | null) {
  return tokens?.claims.realm_access?.roles ?? []
}

export function isAdmin(tokens: Tokens | null) {
  return rolesOf(tokens).includes('ROLE_ADMIN')
}

export function loadTokens(): Tokens | null {
  try {
    const raw = localStorage.getItem(TOKENS_KEY)
    if (!raw) return null
    const parsed = JSON.parse(raw) as Tokens
    if (!parsed.accessToken) return null
    return parsed
  } catch {
    return null
  }
}

export function storeTokens(tokens: Tokens | null) {
  if (tokens) localStorage.setItem(TOKENS_KEY, JSON.stringify(tokens))
  else localStorage.removeItem(TOKENS_KEY)
}

async function requestTokens(body: Record<string, string>, target: AuthTarget, previous?: Tokens, signal?: AbortSignal) {
  const response = await fetch(endpoint('/token'), {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams(body),
    signal,
  })

  if (!response.ok) {
    let description = `Keycloak ${response.status}`
    let code: string | undefined
    try {
      const problem = (await response.json()) as { error_description?: string; error?: string }
      code = problem.error
      description = problem.error_description ?? problem.error ?? description
    } catch {
      // reponse sans corps JSON
    }
    throw new OidcTokenError(description, response.status, code)
  }

  const tokens = tokensFrom((await response.json()) as TokenResponse, target, previous)
  signal?.throwIfAborted()
  storeTokens(tokens)
  return tokens
}

/** Verifie les identifiants aupres du realm et ouvre une session. */
export function signInWithPassword(target: AuthTarget, username: string, password: string) {
  return requestTokens(
    {
      grant_type: 'password',
      client_id: CLIENT_IDS[target],
      username,
      password,
      scope: 'openid profile email',
    },
    target,
  )
}

/** Renouvelle le jeton d'acces a partir du refresh token. */
export async function refreshTokens(tokens: Tokens, signal?: AbortSignal): Promise<Tokens | null> {
  if (!tokens.refreshToken) return null

  try {
    return await requestTokens(
      {
        grant_type: 'refresh_token',
        client_id: CLIENT_IDS[tokens.target],
        refresh_token: tokens.refreshToken,
      },
      tokens.target,
      tokens,
      signal,
    )
  } catch {
    return null
  }
}

/** Termine la session Keycloak en arrière-plan. */
export async function endSession(tokens: Tokens) {
  const body = new URLSearchParams({ client_id: CLIENT_IDS[tokens.target ?? 'student'] })
  if (tokens.refreshToken) {
    body.set('refresh_token', tokens.refreshToken)
  } else if (tokens.idToken) {
    body.set('id_token_hint', tokens.idToken)
  } else {
    return
  }

  const response = await fetch(endpoint('/logout'), {
    method: 'POST',
    body,
    credentials: 'omit',
    keepalive: true,
    // Keycloak 26.0 ne renvoie pas d'en-têtes CORS pour le POST avec id_token_hint.
    mode: tokens.refreshToken ? 'cors' : 'no-cors',
  })
  if (!response.ok && response.type !== 'opaque') {
    throw new Error(`Déconnexion Keycloak (${response.status})`)
  }
}
