import { useState } from 'react'
import { Link } from 'react-router-dom'
import { ArrowLeft, ArrowRight, ArrowUpRight, CheckCircle2, Mail } from 'lucide-react'
import { Brand } from '@/components/Brand'
import { requestPasswordReset } from '@/lib/api'
import { useAuth } from '@/lib/auth'
import { useToast } from '@/lib/toast'

export function ForgotPassword() {
  const { authEnabled } = useAuth()
  const { toast } = useToast()
  const [email, setEmail] = useState('')
  const [loading, setLoading] = useState(false)
  const [sent, setSent] = useState(false)

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault()
    const cleanEmail = email.trim().toLowerCase()
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(cleanEmail)) {
      toast('Veuillez saisir une adresse e-mail valide.', 'error')
      return
    }

    if (!authEnabled) {
      setSent(true)
      toast('Lien de réinitialisation simulé (mode démo).', 'info')
      return
    }

    setLoading(true)
    try {
      await requestPasswordReset(cleanEmail)
      setSent(true)
      toast('Demande envoyée ! Vérifie ta boîte e-mail.', 'success')
    } catch (err) {
      toast(
        err instanceof Error ? err.message : "Impossible d'envoyer le lien de réinitialisation.",
        'error',
      )
    } finally {
      setLoading(false)
    }
  }

  return (
    <div className="flex min-h-dvh flex-col bg-cream">
      {/* Top bar */}
      <div className="mx-auto flex w-full max-w-[80rem] items-center justify-between px-5 py-6 sm:px-8">
        <Brand />
        <Link
          to="/"
          className="inline-flex items-center gap-1.5 text-[12px] font-semibold text-ink-soft transition hover:text-ink"
        >
          Retour au site
          <ArrowUpRight className="size-3.5" />
        </Link>
      </div>

      {/* Centered content */}
      <div className="mx-auto grid w-full max-w-[80rem] flex-1 items-stretch gap-6 px-5 pb-14 sm:px-8 lg:grid-cols-[0.85fr_1.15fr] lg:content-center">
        {/* Left side — dark panel matching Login & Onboarding */}
        <aside className="relative hidden min-h-[26rem] flex-col justify-between overflow-hidden rounded-[2rem] bg-ink p-8 text-cream lg:flex">
          <div className="absolute -right-16 -top-16 size-64 rounded-full border-[40px] border-white/[0.05]" />
          <div>
            <p className="text-[10.5px] font-semibold uppercase tracking-[0.2em] text-cream/40">
              Sécurité TSH
            </p>
            <h1 className="display mt-4 text-[clamp(2.1rem,3.6vw,3rem)]">
              Pas de panique,
              <br />
              on récupère
              <br />
              <span className="font-serif italic text-clay">ton accès.</span>
            </h1>
            <p className="mt-5 text-[13px] leading-relaxed text-cream/55">
              Entre l&apos;adresse e-mail associée à ton compte TSH. Nous t&apos;enverrons un lien
              sécurisé pour choisir un nouveau mot de passe.
            </p>
          </div>

          <div className="mt-8 flex items-center justify-between border-t border-white/10 pt-5 text-[10.5px] text-cream/35">
            <span>Réinitialisation sécurisée</span>
            <span>TSH · 2026</span>
          </div>
        </aside>

        {/* Right side — white card */}
        <main className="flex min-h-[26rem] flex-col rounded-[2rem] border border-ink/[0.07] bg-white p-6 sm:p-8">
          <p className="eyebrow">Mot de passe oublié</p>
          <h2 className="display mt-2 text-[clamp(1.7rem,3vw,2.3rem)]">
            Réinitialise ton <span className="font-serif italic text-clay-deep">mot de passe.</span>
          </h2>

          {sent ? (
            <div className="mt-8 flex flex-1 flex-col items-start justify-center space-y-4">
              <div className="grid size-12 place-items-center rounded-2xl bg-sage/15 text-sage">
                <CheckCircle2 className="size-6" />
              </div>
              <h3 className="text-[18px] font-semibold text-ink">E-mail envoyé</h3>
              <p className="max-w-md text-[13px] leading-relaxed text-ink-soft">
                Si un compte existe avec <strong className="text-ink">{email.trim()}</strong>, tu
                vas recevoir un lien de réinitialisation dans quelques instants.
              </p>
              <div className="flex flex-wrap items-center gap-3 pt-2">
                <Link to="/connexion" className="btn-primary btn-sm">
                  <ArrowLeft className="size-3.5" />
                  Retour à la connexion
                </Link>
                <a
                  href="/mail/"
                  target="_blank"
                  rel="noreferrer"
                  className="btn-ghost btn-sm"
                >
                  Ouvrir la boîte Mailpit
                  <ArrowUpRight className="size-3.5" />
                </a>
              </div>
            </div>
          ) : (
            <form onSubmit={handleSubmit} className="mt-6 flex flex-1 flex-col space-y-4">
              <div>
                <label className="field-label" htmlFor="reset-email">
                  Adresse e-mail
                </label>
                <div className="relative">
                  <Mail className="pointer-events-none absolute left-3.5 top-1/2 size-4 -translate-y-1/2 text-ink-soft" />
                  <input
                    id="reset-email"
                    type="email"
                    required
                    value={email}
                    onChange={(e) => setEmail(e.target.value)}
                    placeholder="nom@exemple.tn"
                    className="field pl-10"
                  />
                </div>
              </div>

              <button
                type="submit"
                disabled={loading}
                className="btn-primary w-full py-3 text-[13.5px] shadow-sm"
              >
                {loading ? (
                  <>
                    <span className="size-4 animate-spin rounded-full border-2 border-white/30 border-t-white" />
                    Envoi en cours…
                  </>
                ) : (
                  <>
                    Envoyer le lien de réinitialisation
                    <ArrowRight className="size-4" />
                  </>
                )}
              </button>

              <p className="mt-auto pt-4 text-center text-[12.5px] text-ink-soft">
                <Link
                  to="/connexion"
                  className="inline-flex items-center gap-1.5 font-semibold text-ink transition hover:text-clay-deep"
                >
                  <ArrowLeft className="size-3.5" />
                  Retour à la connexion
                </Link>
              </p>
            </form>
          )}
        </main>
      </div>
    </div>
  )
}
