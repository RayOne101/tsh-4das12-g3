import { useMemo, useRef, useState } from 'react'
import { Navigate, useNavigate, useSearchParams } from 'react-router-dom'
import {
  ArrowLeft,
  ArrowRight,
  Building2,
  Check,
  Eye,
  EyeOff,
  GraduationCap,
  Loader2,
  Lock,
  Mail,
  Phone,
  Truck,
  Upload,
  User,
} from 'lucide-react'
import { Brand } from '@/components/Brand'
import { useAuth } from '@/lib/auth'
import type { AccountRole } from '@/lib/data'
import { useToast } from '@/lib/toast'
import { cn } from '@/lib/utils'
import { registerAccount } from '@/lib/api'

const accountOptions = [
  {
    value: 'student',
    icon: GraduationCap,
    title: 'Je cherche un logement',
    text: 'Consulter les annonces et organiser mon déménagement.',
    destination: '/logements',
  },
  {
    value: 'owner',
    icon: Building2,
    title: 'Je mets un logement en location',
    text: 'Publier et gérer mes annonces de logement.',
    destination: '/app/annonces/nouvelle',
  },
  {
    value: 'transporter',
    icon: Truck,
    title: 'Je propose un service de transport',
    text: 'Créer mon profil transporteur et proposer mes prestations.',
    destination: '/demenagement?profil=creer',
  },
] as const

export function Onboarding() {
  const navigate = useNavigate()
  const [params] = useSearchParams()
  const { session, isAuthenticated, authEnabled, registerDemo, signIn, updateSessionImage } = useAuth()
  const { toast } = useToast()
  const [step, setStep] = useState(1)
  const [role, setRole] = useState<AccountRole>(() =>
    accountOptions.find((option) => option.value === params.get('role'))?.value ?? 'student',
  )
  const [avatarFile, setAvatarFile] = useState<File | null>(null)
  const [avatarPreview, setAvatarPreview] = useState<string | null>(null)
  const avatarInputRef = useRef<HTMLInputElement>(null)
  const [showPassword, setShowPassword] = useState(false)
  const [showConfirm, setShowConfirm] = useState(false)
  const [form, setForm] = useState({
    nom: '',
    email: '',
    telephone: '',
    password: '',
    confirmPassword: '',
  })
  const [consent, setConsent] = useState(false)
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState('')

  const destination = accountOptions.find((option) => option.value === role)?.destination ?? '/logements'
  const loginPath = `/connexion?returnTo=${encodeURIComponent(destination)}`

  const handleAvatarSelect = (event: React.ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0]
    if (!file) return
    const allowed = ['image/jpeg', 'image/png', 'image/webp']
    if (!allowed.includes(file.type)) {
      toast('Format non supporte (JPEG, PNG ou WebP uniquement)', 'error')
      event.target.value = ''
      return
    }
    if (file.size > 2 * 1024 * 1024) {
      toast('Image trop lourde (2 Mo maximum)', 'error')
      event.target.value = ''
      return
    }
    setAvatarFile(file)
    setAvatarPreview(URL.createObjectURL(file))
  }

  const set = (key: keyof typeof form, value: string) =>
    setForm((current) => ({ ...current, [key]: value }))

  // Controle de saisie et calcul de la force du mot de passe
  const passwordChecks = useMemo(() => {
    const p = form.password
    return {
      length: p.length >= 8,
      upper: /[A-Z]/.test(p),
      lower: /[a-z]/.test(p),
      digit: /\d/.test(p),
      special: /[^a-zA-Z0-9]/.test(p),
    }
  }, [form.password])

  const passwordScore = useMemo(() => {
    const passed = Object.values(passwordChecks).filter(Boolean).length
    if (form.password.length === 0) return { bars: 0, label: '', color: 'bg-ink/10', text: 'text-ink-soft' }
    if (passed <= 2) return { bars: 1, label: 'Faible', color: 'bg-rust', text: 'text-rust' }
    if (passed === 3) return { bars: 2, label: 'Moyen', color: 'bg-amber-500', text: 'text-amber-600' }
    if (passed === 4) return { bars: 3, label: 'Bon', color: 'bg-lime-600', text: 'text-lime-700' }
    return { bars: 4, label: 'Fort', color: 'bg-sage', text: 'text-sage' }
  }, [passwordChecks, form.password.length])

  const isPasswordStrong = Object.values(passwordChecks).every(Boolean)
  const passwordsMatch = form.confirmPassword.length > 0 && form.password === form.confirmPassword

  const totalSteps = 2

  const isPhoneValid = form.telephone.replace(/\D/g, '').length >= 8

  const canContinue =
    step === 1 ||
    (step === 2 &&
      avatarFile !== null &&
      form.nom.trim().length >= 2 &&
      /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(form.email.trim()) &&
      isPhoneValid &&
      isPasswordStrong &&
      passwordsMatch &&
      consent)

  const finish = async () => {
    if (!canContinue || !avatarFile || submitting) return
    const name = form.nom.trim()
    const email = form.email.trim().toLowerCase()
    setSubmitting(true)
    setError('')
    let accountCreated = false
    try {
      if (authEnabled) {
        const created = await registerAccount({
          nom: name,
          email,
          telephone: form.telephone.trim() || null,
          password: form.password,
          role,
          file: avatarFile,
        })
        accountCreated = true
        await signIn('student', email, form.password)
        if (created.photoUrl) updateSessionImage(created.photoUrl)
      } else {
        registerDemo(role, { name, email, image: avatarPreview ?? undefined })
      }
      toast(`Bienvenue sur TSH, ${name.split(' ')[0]} ! Ton compte est prêt.`, 'success')
      navigate(destination, { replace: true })
    } catch (err) {
      if (accountCreated) {
        toast('Ton compte a été créé. Connecte-toi pour continuer.', 'info')
        navigate(loginPath, { replace: true })
      } else {
        setError(err instanceof Error ? err.message : 'Impossible de créer ton compte. Réessaie.')
      }
    } finally {
      setSubmitting(false)
    }
  }

  if (isAuthenticated && !submitting) {
    const accountRole = session?.roles.includes(role) ? role : session?.role
    return <Navigate to={accountOptions.find((option) => option.value === accountRole)?.destination ?? '/logements'} replace />
  }

  return (
    <div className="flex min-h-dvh flex-col bg-cream">
      {/* Top bar */}
      <div className="mx-auto flex w-full max-w-[80rem] items-center justify-between px-5 py-6 sm:px-8">
        <Brand />
        <button
          type="button"
          onClick={() => navigate(loginPath)}
          disabled={submitting}
          className="text-[12px] font-semibold text-ink-soft transition hover:text-ink"
        >
          J'ai déjà un compte · <span className="text-clay-deep underline">Se connecter</span>
        </button>
      </div>

      {/* Centered content */}
      <div className="mx-auto grid w-full max-w-[80rem] flex-1 items-stretch gap-6 px-5 pb-14 sm:px-8 lg:grid-cols-[0.85fr_1.15fr] lg:content-center">
        {/* Left side — info panel */}
        <aside className="relative hidden flex-col justify-between overflow-hidden rounded-[2rem] bg-ink p-8 text-cream lg:flex min-h-[26rem]">
          <div className="absolute -right-16 -top-16 size-64 rounded-full border-[40px] border-white/[0.05]" />
          <div>
            <p className="text-[10.5px] font-semibold uppercase tracking-[0.2em] text-cream/40">
              Inscription TSH
            </p>
            <h1 className="display mt-4 text-[clamp(2.1rem,3.6vw,3rem)]">
              Trois minutes
              <br />
              pour bien
              <br />
              <span className="font-serif italic text-clay">commencer.</span>
            </h1>
            <p className="mt-5 text-[13px] leading-relaxed text-cream/55">
              Crée ton compte et rejoins la communauté TSH : logements vérifiés, colocataires
              compatibles et déménageurs étudiants.
            </p>
          </div>

          <div className="mt-8 flex items-center justify-between border-t border-white/10 pt-5 text-[10.5px] text-cream/35">
            <span>Étape {step} sur {totalSteps}</span>
            <span>TSH · 2026</span>
          </div>
        </aside>

        {/* Right side — stepper form */}
        <main className="flex min-h-[26rem] flex-col rounded-[2rem] border border-ink/[0.07] bg-white p-6 sm:p-8">
          {/* Stepper progress bar */}
          <div className="mb-6 flex items-center gap-2">
            {Array.from({ length: totalSteps }).map((_, i) => (
              <span
                key={i}
                className={cn(
                  'h-1.5 flex-1 rounded-full transition-colors',
                  i + 1 <= step ? 'bg-clay' : 'bg-ink/10',
                )}
              />
            ))}
          </div>

          {/* Fixed-height step container */}
          <div className="flex flex-1 flex-col">
            {/* STEP 1: Rôle */}
            {step === 1 && (
              <div className="flex flex-1 flex-col animate-fade-up">
                <p className="eyebrow">Étape 1 sur {totalSteps} · Ton profil</p>
                <h2 className="display mt-2 text-[clamp(1.7rem,3vw,2.3rem)]">
                  Tu viens ici pour…
                </h2>
                <div className="mb-6 mt-6 grid gap-3 sm:grid-cols-3">
                  {accountOptions.map((option) => (
                    <button
                      key={option.value}
                      type="button"
                      aria-pressed={role === option.value}
                      onClick={() => setRole(option.value)}
                      className={cn(
                        'rounded-[1.4rem] border p-5 text-left transition',
                        role === option.value
                          ? 'border-ink bg-ink text-cream shadow-md'
                          : 'border-ink/10 bg-cream/40 hover:border-ink/30',
                      )}
                    >
                      <option.icon
                        className={cn('size-5', role === option.value ? 'text-clay' : 'text-ink-soft')}
                      />
                      <p className="mt-3 text-[15px] font-semibold">{option.title}</p>
                      <p
                        className={cn(
                          'mt-1 text-[12px] leading-relaxed',
                          role === option.value ? 'text-cream/65' : 'text-ink-soft',
                        )}
                      >
                        {option.text}
                      </p>
                    </button>
                  ))}
                </div>
              </div>
            )}

            {/* STEP 2: Coordonnées & Mot de passe */}
            {step === 2 && (
              <div className="flex flex-1 flex-col animate-fade-up">
                <p className="eyebrow">Étape 2 sur {totalSteps} · Coordonnées</p>
                <h2 className="display mt-2 text-[clamp(1.7rem,3vw,2.3rem)]">
                  Création de ton compte
                </h2>

                <div className="mt-5 grid gap-3.5 sm:grid-cols-2">
                  {/* Photo de profil (obligatoire) */}
                  <div
                    className={cn(
                      'flex items-center gap-4 rounded-2xl border p-3.5 sm:col-span-2 transition-colors',
                      avatarFile
                        ? 'border-sage/40 bg-sage/[0.04]'
                        : 'border-clay/35 bg-cream/50',
                    )}
                  >
                    <div className="relative size-14 shrink-0 overflow-hidden rounded-full border border-ink/10 bg-cream">
                      {avatarPreview ? (
                        <img src={avatarPreview} alt="Apercu" className="size-full object-cover" />
                      ) : (
                        <div className="grid size-full place-items-center text-ink-soft">
                          <User className="size-6" />
                        </div>
                      )}
                    </div>
                    <div className="min-w-0 flex-1">
                      <p className="text-[13px] font-semibold text-ink">
                        Photo de profil <span className="text-rust">*</span>
                      </p>
                      <p className="text-[11px] text-ink-soft">
                        JPEG, PNG ou WebP (max 2 Mo) ·{' '}
                        <span className={cn('font-medium', avatarFile ? 'text-sage' : 'text-rust')}>
                          {avatarFile ? 'Photo sélectionnée' : 'Obligatoire'}
                        </span>
                      </p>
                    </div>
                    <input
                      ref={avatarInputRef}
                      type="file"
                      accept="image/jpeg,image/png,image/webp"
                      onChange={handleAvatarSelect}
                      className="hidden"
                    />
                    <button
                      type="button"
                      onClick={() => avatarInputRef.current?.click()}
                      className="inline-flex items-center gap-1.5 rounded-xl border border-ink/15 bg-white px-3 py-1.5 text-[11.5px] font-medium text-ink transition hover:bg-cream"
                    >
                      <Upload className="size-3 text-ink-soft" />
                      {avatarPreview ? 'Changer' : 'Choisir *'}
                    </button>
                  </div>

                  <div className="sm:col-span-2">
                    <label className="field-label" htmlFor="nom">
                      Nom complet
                    </label>
                    <div className="relative">
                      <User className="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-ink-soft" />
                      <input
                        id="nom"
                        required
                        maxLength={100}
                        value={form.nom}
                        onChange={(e) => set('nom', e.target.value)}
                        placeholder="Yasmine Chaabane"
                        className="field pl-9"
                      />
                    </div>
                  </div>

                  <div>
                    <label className="field-label" htmlFor="reg-email">
                      Adresse e-mail
                    </label>
                    <div className="relative">
                      <Mail className="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-ink-soft" />
                      <input
                        id="reg-email"
                        type="email"
                        required
                        maxLength={254}
                        value={form.email}
                        onChange={(e) => set('email', e.target.value)}
                        placeholder="nom@exemple.tn"
                        className="field pl-9"
                      />
                    </div>
                  </div>

                  <div>
                    <label className="field-label" htmlFor="reg-phone">
                      Téléphone <span className="text-rust">*</span>
                    </label>
                    <div className="relative">
                      <Phone className="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-ink-soft" />
                      <input
                        id="reg-phone"
                        type="tel"
                        required
                        maxLength={20}
                        value={form.telephone}
                        onChange={(e) => set('telephone', e.target.value)}
                        placeholder="+216 22 123 456"
                        className="field pl-9"
                      />
                    </div>
                    {form.telephone.length > 0 && !isPhoneValid && (
                      <p className="mt-1 text-[10.5px] text-rust">
                        8 chiffres minimum requis
                      </p>
                    )}
                  </div>

                  <div>
                    <label className="field-label" htmlFor="reg-password">
                      Mot de passe <span className="text-rust">*</span>
                    </label>
                    <div className="relative">
                      <Lock className="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-ink-soft" />
                      <input
                        id="reg-password"
                        type={showPassword ? 'text' : 'password'}
                        required
                        autoComplete="new-password"
                        maxLength={128}
                        value={form.password}
                        onChange={(e) => set('password', e.target.value)}
                        placeholder="••••••••"
                        className="field pl-9 pr-10"
                      />
                      <button
                        type="button"
                        onClick={() => setShowPassword((v) => !v)}
                        aria-label={showPassword ? 'Masquer le mot de passe' : 'Afficher le mot de passe'}
                        className="absolute right-3 top-1/2 -translate-y-1/2 text-ink-soft transition hover:text-ink"
                      >
                        {showPassword ? <EyeOff className="size-4" /> : <Eye className="size-4" />}
                      </button>
                    </div>

                    {form.password.length > 0 && (
                      <div className="mt-2">
                        <div className="flex gap-1">
                          {[1, 2, 3, 4].map((i) => (
                            <div
                              key={i}
                              className={cn(
                                'h-1 flex-1 rounded-full transition-all',
                                i <= passwordScore.bars ? passwordScore.color : 'bg-ink/10',
                              )}
                            />
                          ))}
                        </div>
                        <div className="mt-1 flex items-center justify-between">
                          <span className={cn('text-[10px] font-semibold', passwordScore.text)}>
                            Force : {passwordScore.label}
                          </span>
                        </div>
                        <ul className="mt-1.5 grid grid-cols-2 gap-1">
                          {(
                            [
                              [passwordChecks.length, '8 caractères min.'],
                              [passwordChecks.upper, 'Une majuscule'],
                              [passwordChecks.lower, 'Une minuscule'],
                              [passwordChecks.digit, 'Un chiffre'],
                              [passwordChecks.special, 'Un caractère spécial'],
                            ] as const
                          ).map(([ok, label]) => (
                            <li
                              key={label}
                              className={cn(
                                'flex items-center gap-1 text-[10px]',
                                ok ? 'text-sage font-medium' : 'text-ink-soft',
                              )}
                            >
                              <Check className={cn('size-3 shrink-0', ok ? 'text-sage' : 'opacity-25')} />
                              {label}
                            </li>
                          ))}
                        </ul>
                      </div>
                    )}
                  </div>

                  <div>
                    <label className="field-label" htmlFor="reg-confirm">
                      Confirmer mot de passe <span className="text-rust">*</span>
                    </label>
                    <div className="relative">
                      <Lock className="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-ink-soft" />
                      <input
                        id="reg-confirm"
                        type={showConfirm ? 'text' : 'password'}
                        required
                        autoComplete="new-password"
                        maxLength={128}
                        value={form.confirmPassword}
                        onChange={(e) => set('confirmPassword', e.target.value)}
                        placeholder="••••••••"
                        className="field pl-9 pr-10"
                      />
                      <button
                        type="button"
                        onClick={() => setShowConfirm((v) => !v)}
                        aria-label={showConfirm ? 'Masquer la confirmation' : 'Afficher la confirmation'}
                        className="absolute right-3 top-1/2 -translate-y-1/2 text-ink-soft transition hover:text-ink"
                      >
                        {showConfirm ? <EyeOff className="size-4" /> : <Eye className="size-4" />}
                      </button>
                    </div>
                    {form.confirmPassword.length > 0 && (
                      <p className={cn('mt-1 text-[10.5px]', passwordsMatch ? 'text-sage' : 'text-rust')}>
                        {passwordsMatch
                          ? '✓ Les mots de passe correspondent'
                          : '✗ Les mots de passe ne correspondent pas'}
                      </p>
                    )}
                  </div>
                </div>

                <label className="mt-4 flex cursor-pointer items-start gap-3 rounded-xl bg-cream p-3.5 transition hover:bg-cream-deep/40">
                  <span
                    className={cn(
                      'mt-0.5 grid size-4 shrink-0 place-items-center rounded-[5px] border transition-colors',
                      consent ? 'border-ink bg-ink text-cream' : 'border-ink/25',
                    )}
                  >
                    {consent && <Check className="size-2.5" />}
                  </span>
                  <input
                    type="checkbox"
                    checked={consent}
                    onChange={(e) => setConsent(e.target.checked)}
                    className="sr-only"
                  />
                  <span className="text-[11.5px] leading-relaxed text-ink-soft">
                    J'accepte les Conditions Générales d'Utilisation et la politique de
                    confidentialité de TSH.
                  </span>
                </label>
                {error && <p role="alert" className="my-3 text-sm font-medium text-red-700">{error}</p>}
              </div>
            )}

            {/* Stepper navigation */}
            <div className="mt-auto flex items-center justify-between border-t border-ink/[0.07] pt-5">
              <button
                type="button"
                onClick={() => setStep((s) => Math.max(1, s - 1))}
                disabled={step === 1 || submitting}
                className="btn-ghost btn-sm disabled:invisible"
              >
                <ArrowLeft className="size-3.5" />
                Retour
              </button>
              {step < totalSteps ? (
                <button
                  type="button"
                  onClick={() => setStep((s) => s + 1)}
                  disabled={!canContinue || submitting}
                  className="btn-primary btn-sm"
                >
                  Continuer
                  <ArrowRight className="size-3.5" />
                </button>
              ) : (
                <button
                  type="button"
                  onClick={finish}
                  disabled={!canContinue || submitting}
                  className="btn-primary btn-sm"
                >
                  {submitting ? (
                    <>
                      <Loader2 className="size-3.5 animate-spin" />
                      Création du compte…
                    </>
                  ) : (
                    <>
                      Créer mon compte TSH
                      <Check className="size-3.5" />
                    </>
                  )}
                </button>
              )}
            </div>
          </div>
        </main>
      </div>
    </div>
  )
}
