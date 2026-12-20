import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import type { AccountRole, Role } from './data'
import { avatar } from './data'
import { USE_MOCKS, getProfile, setAccessToken } from './api'
import {
  AUTH_ENABLED,
  endSession,
  isAdmin,
  loadTokens,
  refreshTokens,
  rolesOf,
  signInWithPassword,
  storeTokens,
  type AuthTarget,
  type Tokens,
} from './oidc'

export interface Session {
  role: Role
  roles: Role[]
  name: string
  email: string
  image: string
  expiresAt: number
}

type DemoIdentity = Pick<Session, 'name' | 'email'> & Partial<Pick<Session, 'image'>>
type DemoAccount = Omit<Session, 'expiresAt'>

interface AuthContextValue {
  session: Session | null
  userId: string | null
  isAuthenticated: boolean
  /** true si la connexion reelle Keycloak est configuree (VITE_KEYCLOAK_URL). */
  authEnabled: boolean
  login: (role?: Role, identity?: DemoIdentity) => void
  registerDemo: (role: AccountRole, identity: DemoIdentity) => void
  addTransporterRole: () => void
  /** Verifie les identifiants aupres de Keycloak et ouvre la session. */
  signIn: (
    target: AuthTarget,
    username: string,
    password: string,
    options?: { requireAdmin?: boolean },
  ) => Promise<Tokens>
  logout: () => void
  switchRole: (role: Role) => void
  expire: () => void
  /** Met a jour l'image de profil dans la session et le stockage local. */
  updateSessionImage: (imageUrl: string) => void
}

const STORAGE_KEY = 'tsh.demo.session'
const USER_AVATAR_KEY = 'tsh.user.avatar'
const MARKETPLACE_CHAT_KEY = 'tsh.marketplace.chat.threads'
const USER_SCOPED_KEYS = [STORAGE_KEY, USER_AVATAR_KEY, MARKETPLACE_CHAT_KEY, 'tsh.oidc.tokens']

const profiles: Record<Exclude<Role, 'guest'>, { name: string; email: string; image: string }> = {
  user: {
    name: 'Yasmine Chaabane',
    email: 'yasmine.c@tsh.tn',
    image: avatar(44),
  },
  student: {
    name: 'Yasmine Chaabane',
    email: 'yasmine.c@tsh.tn',
    image: avatar(44),
  },
  owner: {
    name: 'Amel Ben Salah',
    email: 'amel.bensalah@tsh.tn',
    image: avatar(47),
  },
  transporter: {
    name: 'Karim Trabelsi',
    email: 'karim.transport@tsh.tn',
    image: avatar(25),
  },
  admin: {
    name: 'Sami Moderateur',
    email: 'sami.moderateur@tsh.tn',
    image: avatar(60),
  },
}

function clearUserState() {
  try {
    for (const key of USER_SCOPED_KEYS) {
      localStorage.removeItem(key)
      sessionStorage.removeItem(key)
    }
    // purge any other user-scoped app keys while preserving unrelated settings
    for (const store of [localStorage, sessionStorage]) {
      const toRemove: string[] = []
      for (let i = 0; i < store.length; i++) {
        const k = store.key(i)
        if (k && (k.startsWith('tsh.demo.') || k.startsWith('tsh.oidc.') || k.startsWith('tsh.user.') || k.startsWith('tsh.marketplace.chat.'))) {
          toRemove.push(k)
        }
      }
      toRemove.forEach((k) => store.removeItem(k))
    }
  } catch {
    // ignore storage errors
  }
}

const AuthContext = createContext<AuthContextValue | null>(null)

function demoAccountKey(email: string) {
  return `tsh.demo.account.${email.trim().toLowerCase()}`
}

function readDemoAccount(email: string): DemoAccount | null {
  try {
    const saved = localStorage.getItem(demoAccountKey(email))
    return saved ? JSON.parse(saved) as DemoAccount : null
  } catch {
    return null
  }
}

function demoAccount(role: Exclude<Role, 'guest'>, identity?: DemoIdentity): DemoAccount {
  const profile = profiles[role]
  return { role, roles: [role === 'user' ? 'student' : role], ...profile, ...identity, image: identity?.image ?? profile.image }
}

function demoSessionFor(account: DemoAccount): Session {
  return { ...account, expiresAt: Date.now() + 15 * 60 * 1000 }
}

function readSession(): Session | null {
  try {
    const raw = localStorage.getItem(STORAGE_KEY)
    if (!raw) return null
    const parsed = JSON.parse(raw) as Session
    if (!parsed?.role || parsed.role === 'guest') return null
    if (parsed.expiresAt && parsed.expiresAt < Date.now()) return null
    return { ...parsed, roles: parsed.roles ?? [parsed.role === 'user' ? 'student' : parsed.role] }
  } catch {
    return null
  }
}

/** Traduit les jetons Keycloak en session affichee par l'interface. */
function sessionFromTokens(tokens: Tokens, hasTransportProfile: boolean): Session {
  const claims = tokens.claims
  const name =
    claims.name ||
    [claims.given_name, claims.family_name].filter(Boolean).join(' ') ||
    claims.preferred_username ||
    'Utilisateur TSH'

  const tokenRoles = rolesOf(tokens)
  const roles: Role[] = []
  if (tokenRoles.includes('ROLE_ADMIN')) roles.push('admin')
  if (tokenRoles.includes('ROLE_PROPRIETAIRE')) roles.push('owner')
  if (tokenRoles.includes('ROLE_TRANSPORTEUR')) roles.push('transporter')
  if (roles.length === 0 && tokenRoles.includes('ROLE_USER')) roles.push('student')
  if (hasTransportProfile && !roles.includes('transporter')) roles.push('transporter')

  return {
    role: roles[0] ?? 'user',
    roles,
    name,
    email: claims.email ?? claims.preferred_username ?? '',
    image: claims.picture ?? avatar(44),
    expiresAt: tokens.expiresAt,
  }
}

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const navigate = useNavigate()
  const [avatarOverride, setAvatarOverride] = useState<string | null>(() => {
    try {
      return localStorage.getItem(USER_AVATAR_KEY)
    } catch {
      return null
    }
  })
  const [profileOverride, setProfileOverride] = useState<{
    name?: string
    email?: string
    image?: string
  } | null>(null)
  const [demoSession, setDemoSession] = useState<Session | null>(() =>
    AUTH_ENABLED ? null : readSession(),
  )
  const [tokens, setTokens] = useState<Tokens | null>(() => (AUTH_ENABLED ? loadTokens() : null))
  const refreshRequest = useRef<AbortController | null>(null)
  const [transportProfileSubject, setTransportProfileSubject] = useState<string | null>(null)

  // Le jeton d'acces est lu par lib/api.ts a chaque appel.
  useEffect(() => {
    setAccessToken(tokens?.accessToken ?? null)
  }, [tokens])

  // Synchronise le vrai profil (nom, email, photoUrl MinIO) depuis le microservice User apres connexion.
  useEffect(() => {
    if (!AUTH_ENABLED || USE_MOCKS || !tokens?.accessToken) {
      setProfileOverride(null)
      return
    }
    let cancelled = false
    // Force l'utilisation du jeton courant (pas un ancien jeton en cache)
    setAccessToken(tokens.accessToken)
    setProfileOverride(null)
    getProfile()
      .then((profile) => {
        if (cancelled) return
        setProfileOverride({
          name: profile.nom,
          email: profile.email,
          image: profile.photoUrl ?? undefined,
        })
        if (profile.photoUrl) {
          try {
            localStorage.setItem(USER_AVATAR_KEY, profile.photoUrl)
          } catch {
            // ignore
          }
          setAvatarOverride(profile.photoUrl)
        }
      })
      .catch(() => {
        // Si le microservice User est momentannement indisponible, on garde les claims du JWT.
      })
    return () => {
      cancelled = true
    }
  }, [tokens?.accessToken])

  useEffect(() => {
    if (AUTH_ENABLED) return
    if (demoSession) localStorage.setItem(STORAGE_KEY, JSON.stringify(demoSession))
    else localStorage.removeItem(STORAGE_KEY)
  }, [demoSession])

  // Renouvelle le jeton une minute avant expiration (duree Keycloak : 15 min).
  useEffect(() => {
    if (!tokens) return
    const request = new AbortController()
    refreshRequest.current = request
    const delay = Math.max(tokens.expiresAt - Date.now() - 60_000, 0)
    const timer = window.setTimeout(async () => {
      const refreshed = await refreshTokens(tokens, request.signal)
      if (request.signal.aborted) return
      setTokens(refreshed)
      if (!refreshed) storeTokens(null)
    }, delay)
    return () => {
      window.clearTimeout(timer)
      request.abort()
      if (refreshRequest.current === request) refreshRequest.current = null
    }
  }, [tokens])

  const login = useCallback((role: Role = 'student', identity?: DemoIdentity) => {
    if (AUTH_ENABLED) return
    const safeRole = role === 'guest' ? 'student' : role
    const saved = safeRole !== 'admin' && identity ? readDemoAccount(identity.email) : null
    setDemoSession(demoSessionFor(saved ?? demoAccount(safeRole, identity)))
  }, [])

  const registerDemo = useCallback((role: AccountRole, identity: DemoIdentity) => {
    if (AUTH_ENABLED) return
    if (readDemoAccount(identity.email)) throw new Error('Cette adresse e-mail est déjà utilisée.')
    const account = demoAccount(role, identity)
    localStorage.setItem(demoAccountKey(account.email), JSON.stringify(account))
    setDemoSession(demoSessionFor(account))
  }, [])

  const addTransporterRole = useCallback(() => {
    if (tokens) {
      setTransportProfileSubject(tokens.claims.sub)
      return
    }
    if (!demoSession || demoSession.roles.includes('transporter')) return
    const { expiresAt, ...account } = demoSession
    const updated = { ...account, roles: [...account.roles, 'transporter' as const] }
    localStorage.setItem(demoAccountKey(account.email), JSON.stringify(updated))
    setDemoSession({ ...updated, expiresAt })
  }, [tokens, demoSession])

  const signIn = useCallback(
    async (
      target: AuthTarget,
      username: string,
      password: string,
      options?: { requireAdmin?: boolean },
    ) => {
      // Purge complete de l'ancien etat utilisateur avant d'ouvrir une nouvelle session
      clearUserState()
      setAvatarOverride(null)
      setProfileOverride(null)
      setDemoSession(null)
      setTokens(null)
      setAccessToken(null)

      const next = await signInWithPassword(target, username, password)
      if (options?.requireAdmin && !isAdmin(next)) {
        clearUserState()
        storeTokens(null)
        setTokens(null)
        setAccessToken(null)
        throw new Error('ROLE_ADMIN requis')
      }
      storeTokens(next)
      setAccessToken(next.accessToken)
      setTokens(next)
      return next
    },
    [],
  )

  const updateSessionImage = useCallback((imageUrl: string) => {
    try {
      localStorage.setItem(USER_AVATAR_KEY, imageUrl)
    } catch {
      // stockage local indisponible
    }
    setAvatarOverride(imageUrl)
    setDemoSession((current) => (current ? { ...current, image: imageUrl } : current))
  }, [])

  const logout = useCallback(() => {
<<<<<<< ours
    const currentTokens = tokens
    // Supprime tout l'etat utilisateur local (token, profil, caches) avant de quitter
    clearUserState()
=======
    const loginPath = isAdmin(tokens) || demoSession?.role === 'admin' ? '/admin/connexion' : '/connexion'
    try {
      localStorage.removeItem('tsh.user.avatar')
    } catch {
      // stockage local indisponible
    }
>>>>>>> theirs
    setAvatarOverride(null)
    setProfileOverride(null)
    setDemoSession(null)
    setTokens(null)
    storeTokens(null)
    setAccessToken(null)
    if (AUTH_ENABLED) {
<<<<<<< ours
      // Deconnexion complete cote Keycloak (termine la session SSO)
      endSession(currentTokens?.target ?? 'student', currentTokens?.idToken ?? null)
    }
  }, [tokens])
=======
      refreshRequest.current?.abort()
      setTokens(null)
      setTransportProfileSubject(null)
      storeTokens(null)
      setAccessToken(null)
      if (tokens) {
        void endSession(tokens).catch((error: unknown) => {
          console.warn('La déconnexion Keycloak a échoué.', error)
        })
      }
    } else {
      localStorage.removeItem(STORAGE_KEY)
      setDemoSession(null)
    }
    navigate(loginPath, { replace: true })
  }, [demoSession?.role, navigate, tokens])
>>>>>>> theirs

  const switchRole = useCallback(
    (role: Role) => {
      if (AUTH_ENABLED) return
      if (role === 'guest') {
        setDemoSession(null)
        return
      }
      setDemoSession(demoSessionFor(demoAccount(role)))
    },
    [],
  )

  const expire = useCallback(() => {
    clearUserState()
    setAvatarOverride(null)
    setProfileOverride(null)
    setTokens(null)
    storeTokens(null)
    setAccessToken(null)
    setDemoSession(null)
  }, [])

  const session = useMemo(() => {
    const base = tokens ? sessionFromTokens(tokens, transportProfileSubject === tokens.claims.sub) : demoSession
    if (!base) return null
    return {
      ...base,
      ...(profileOverride?.name ? { name: profileOverride.name } : {}),
      ...(profileOverride?.email ? { email: profileOverride.email } : {}),
      image: avatarOverride || profileOverride?.image || base.image,
    }
  }, [tokens, demoSession, transportProfileSubject, avatarOverride, profileOverride])

  const userId = AUTH_ENABLED ? (tokens?.claims.sub ?? null) : null

  const value = useMemo<AuthContextValue>(
    () => ({
      session,
      userId,
      isAuthenticated: Boolean(session),
      authEnabled: AUTH_ENABLED,
      login,
      registerDemo,
      addTransporterRole,
      signIn,
      logout,
      switchRole,
      expire,
      updateSessionImage,
    }),
<<<<<<< ours
    [session, userId, login, signIn, logout, switchRole, expire, updateSessionImage],
=======
    [session, login, registerDemo, addTransporterRole, signIn, logout, switchRole, expire, updateSessionImage],
>>>>>>> theirs
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth() {
  const ctx = useContext(AuthContext)
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider')
  return ctx
}
