type StripeError = { type: string; message?: string }

export interface TransportCardElement {
  mount(container: HTMLElement): void
  destroy(): void
  on(event: 'ready', listener: () => void): void
  on(event: 'loaderror', listener: (event: { error: StripeError }) => void): void
}

interface StripeElements {
  create(element: 'payment'): TransportCardElement
}

interface StripeClient {
  elements(options: { clientSecret: string }): StripeElements
  confirmPayment(options: {
    elements: StripeElements
    confirmParams: { return_url: string }
    redirect: 'if_required'
  }): Promise<{ error?: StripeError }>
}

type StripeFactory = (key: string, options: { locale: 'fr' }) => StripeClient

const STRIPE_JS = 'https://js.stripe.com/v3/'
let loadingStripe: Promise<StripeFactory> | undefined

function loadStripe(): Promise<StripeFactory> {
  const stripeWindow = window as Window & { Stripe?: StripeFactory }
  if (stripeWindow.Stripe) return Promise.resolve(stripeWindow.Stripe)
  loadingStripe ??= new Promise((resolve, reject) => {
    const script = document.createElement('script')
    script.src = STRIPE_JS
    script.async = true
    const fail = () => {
      script.remove()
      loadingStripe = undefined
      reject(new Error('Le formulaire de paiement Stripe est indisponible.'))
    }
    script.addEventListener('error', fail, { once: true })
    script.addEventListener('load', () => {
      if (stripeWindow.Stripe) resolve(stripeWindow.Stripe)
      else fail()
    }, { once: true })
    document.head.append(script)
  })
  return loadingStripe
}

const stripePublishableKey = (import.meta.env.VITE_STRIPE_PUBLISHABLE_KEY ?? '').trim()

export const stripeTestEnabled = stripePublishableKey.startsWith('pk_test_')

export async function createTransportCard(clientSecret: string) {
  if (!stripeTestEnabled) throw new Error('Le paiement Stripe de test doit être configuré.')
  const stripe = (await loadStripe())(stripePublishableKey, { locale: 'fr' })
  const elements = stripe.elements({ clientSecret })

  return {
    element: elements.create('payment'),
    confirm: (returnUrl: string) =>
      stripe.confirmPayment({ elements, confirmParams: { return_url: returnUrl }, redirect: 'if_required' }),
  }
}
