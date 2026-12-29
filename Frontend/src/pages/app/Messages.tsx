import { useEffect, useRef, useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import {
  ArrowLeft,
  ArrowUpRight,
  Info,
  MessageSquare,
  MoreHorizontal,
  Paperclip,
  Search,
  Send,
  ShieldCheck,
  Smile,
  Truck,
} from 'lucide-react'
import { PageHeader } from '@/components/AppBits'
import { ApiError, USE_MOCKS } from '@/lib/api'
import { useAuth } from '@/lib/auth'
import { conversations as seed, type Conversation } from '@/lib/data'
import { useToast } from '@/lib/toast'
import {
  getTransportMessages,
  listTransportConversations,
  markTransportMessagesRead,
  maxTransportMessageLength,
  openTransportConversation,
  sendTransportMessage,
  transportMessageReadEvent,
  type TransportChatMessage,
  type TransportChatSummary,
  type TransportContactKind,
} from '@/lib/transportChat'
import { cn } from '@/lib/utils'

const transportTopic = 'Déménagement'
const contactKinds: TransportContactKind[] = ['transporter', 'request', 'reservation', 'quote']
const messageDate = new Intl.DateTimeFormat('fr-TN', { dateStyle: 'short', timeStyle: 'short' })

interface InboxEntry {
  id: string
  name: string
  topic: string
  avatar?: string
  unread?: number
  lastAt: string
  preview: string
}

function formatMessageDate(value: string | null) {
  if (!value) return ''
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? '' : messageDate.format(date)
}

function errorMessage(error: unknown, fallback: string) {
  return error instanceof ApiError && error.message && !/^API \d+$/.test(error.message) ? error.message : fallback
}

function pollConversation(load: (signal: AbortSignal) => Promise<void>, interval: number) {
  const request = new AbortController()
  let timer: number | undefined
  let busy = false

  async function refresh() {
    if (busy || request.signal.aborted || document.hidden) return
    window.clearTimeout(timer)
    busy = true
    try {
      await load(request.signal)
    } finally {
      busy = false
      if (!request.signal.aborted && !document.hidden) timer = window.setTimeout(refresh, interval)
    }
  }

  void refresh()
  window.addEventListener('focus', refresh)
  window.addEventListener('online', refresh)
  document.addEventListener('visibilitychange', refresh)
  return () => {
    request.abort()
    window.clearTimeout(timer)
    window.removeEventListener('focus', refresh)
    window.removeEventListener('online', refresh)
    document.removeEventListener('visibilitychange', refresh)
  }
}

export function Messages() {
  const { session, authEnabled } = useAuth()
  return session ? <MessagesInbox key={session.email} transportEnabled={authEnabled && !USE_MOCKS} /> : null
}

function MessagesInbox({ transportEnabled }: { transportEnabled: boolean }) {
  const [params, setParams] = useSearchParams()
  const [housingConversations, setHousingConversations] = useState<Conversation[]>(USE_MOCKS ? seed : [])
  const [activeHousingId, setActiveHousingId] = useState(USE_MOCKS ? seed[0]?.id : undefined)
  const [housingThreadOpen, setHousingThreadOpen] = useState(false)
  const [transportConversations, setTransportConversations] = useState<TransportChatSummary[]>([])
  const [defaultTransportId, setDefaultTransportId] = useState<string>()
  const transportRevision = useRef(0)
  const [listLoading, setListLoading] = useState(transportEnabled)
  const [listError, setListError] = useState<string | null>(null)
  const [listRetry, setListRetry] = useState(0)
  const [contactFailure, setContactFailure] = useState<{ key: string; message: string }>()
  const [contactRetry, setContactRetry] = useState(0)
  const [query, setQuery] = useState('')

  const requestedId = params.get('conversation')
  const contactId = params.get('contactId')
  const contactKind = contactKinds.find((kind) => kind === params.get('contact'))
  const hasContact = params.has('contact') || params.has('contactId')
  const transportOnly = hasContact || params.get('scope') === 'transport'
  const visibleHousing = transportOnly ? [] : housingConversations
  const contactKey = `${contactKind}:${contactId}`
  const contactError = !hasContact ? null
    : !contactKind || !contactId ? 'Ce lien de conversation est incomplet.'
      : !transportEnabled ? 'La messagerie de déménagement nécessite une connexion à un compte TSH réel.'
        : contactFailure?.key === contactKey ? contactFailure.message : null
  const mobileThread = hasContact || Boolean(requestedId) || (!transportOnly && housingThreadOpen)
  const firstConversation = visibleHousing.some(({ id }) => id === activeHousingId) ? activeHousingId
    : transportConversations.find(({ id }) => id === defaultTransportId)?.id ?? transportConversations[0]?.id
  const activeId = hasContact ? null : requestedId ?? firstConversation
  const activeTransport = transportConversations.find(({ id }) => id === activeId)
  const activeHousing = visibleHousing.find(({ id }) => id === activeId)

  useEffect(() => {
    if (!transportEnabled) return
    return pollConversation(async (signal) => {
      const revision = transportRevision.current
      try {
        const conversations = await listTransportConversations(signal)
        if (signal.aborted) return
        // Une ouverture ou un envoi peut se terminer pendant ce chargement.
        if (revision === transportRevision.current) {
          setTransportConversations(conversations)
          setDefaultTransportId((current) => current ?? (conversations.find(({ unread }) => unread > 0) ?? conversations[0])?.id)
        }
        setListError(null)
      } catch (error) {
        if (!signal.aborted) setListError(errorMessage(error, 'Impossible de charger les conversations de déménagement.'))
      } finally {
        if (!signal.aborted) setListLoading(false)
      }
    }, 5000)
  }, [listRetry, transportEnabled])

  useEffect(() => {
    if (!transportEnabled) return
    function refreshUnread() {
      transportRevision.current += 1
      setListRetry((current) => current + 1)
    }
    window.addEventListener(transportMessageReadEvent, refreshUnread)
    return () => window.removeEventListener(transportMessageReadEvent, refreshUnread)
  }, [transportEnabled])

  useEffect(() => {
    if (!transportEnabled || !contactKind || !contactId) return
    const request = new AbortController()
    setContactFailure(undefined)
    void openTransportConversation(contactKind, contactId, request.signal)
      .then((conversation) => {
        if (request.signal.aborted) return
        transportRevision.current += 1
        setTransportConversations((current) => {
          const existing = current.find(({ id }) => id === conversation.id)
          return existing ? current : [conversation, ...current]
        })
        setDefaultTransportId(conversation.id)
        setParams({ scope: 'transport', conversation: conversation.id }, { replace: true })
      })
      .catch((error: unknown) => {
        if (request.signal.aborted) return
        setContactFailure({
          key: contactKey,
          message: errorMessage(error, 'Impossible d’ouvrir cette conversation.'),
        })
      })
    return () => request.abort()
  }, [contactId, contactKey, contactKind, contactRetry, setParams, transportEnabled])

  function selectConversation(id: string) {
    if (!visibleHousing.some((conversation) => conversation.id === id)) {
      setHousingThreadOpen(false)
      setDefaultTransportId(id)
      setParams({ scope: 'transport', conversation: id })
      return
    }

    setActiveHousingId(id)
    setHousingThreadOpen(true)
    if (hasContact || requestedId) setParams({}, { replace: true })
    setHousingConversations((current) =>
      current.map((conversation) => conversation.id === id ? { ...conversation, unread: 0 } : conversation),
    )
  }

  function sendHousingMessage(id: string, text: string) {
    setHousingConversations((current) =>
      current.map((conversation) => conversation.id === id
        ? {
            ...conversation,
            unread: 0,
            lastAt: 'maintenant',
            messages: [
              ...conversation.messages,
              { id: String(Date.now()), from: 'me', text, at: 'maintenant' },
            ],
          }
        : conversation),
    )
  }

  function updateTransportPreview(id: string, message: TransportChatMessage) {
    transportRevision.current += 1
    setTransportConversations((current) => {
      const conversation = current.find((entry) => entry.id === id)
      if (!conversation || (conversation.lastAt && Date.parse(conversation.lastAt) > Date.parse(message.createdAt))) return current
      const updated = { ...conversation, lastAt: message.createdAt, lastMessage: message.text }
      return [updated, ...current.filter((entry) => entry.id !== id)]
    })
  }

  const inbox: InboxEntry[] = [
    ...visibleHousing.map((conversation) => ({
      id: conversation.id,
      name: conversation.name,
      topic: conversation.listing,
      avatar: conversation.avatar,
      unread: conversation.unread,
      lastAt: conversation.lastAt,
      preview: conversation.messages.at(-1)?.text ?? 'Aucun message',
    })),
    ...transportConversations.map((conversation) => ({
      id: conversation.id,
      name: conversation.name,
      topic: transportTopic,
      unread: conversation.unread,
      lastAt: formatMessageDate(conversation.lastAt),
      preview: conversation.lastMessage ?? 'Aucun message',
    })),
  ]
  const filtered = inbox.filter(({ name, topic }) =>
    `${name} ${topic}`.toLowerCase().includes(query.toLowerCase()),
  )
  const noThreadMessage = hasContact
    ? contactError ?? 'Ouverture de la conversation…'
    : listLoading
      ? 'Chargement des conversations…'
      : listError ?? (requestedId ? 'Cette conversation est introuvable.' : inbox.length > 0
        ? 'Sélectionne une conversation.' : 'Choisis un transporteur dans Déménagement pour lui écrire.')

  function showInbox() {
    setHousingThreadOpen(false)
    if (hasContact || requestedId) setParams(transportOnly || activeTransport ? { scope: 'transport' } : {}, { replace: true })
  }

  return (
    <>
      <PageHeader
        eyebrow="Messagerie"
        title="Tes conversations"
        description={activeHousing ? 'Les échanges restent sur TSH jusqu’à la signature. Ne partage jamais tes coordonnées bancaires ici.' : undefined}
        actions={
          <Link to={activeHousing ? '/logements' : '/demenagement'} className="btn-ghost btn-sm">
            {activeHousing ? 'Trouver un logement' : 'Voir les déménagements'}
            <ArrowUpRight className="size-3.5" />
          </Link>
        }
      />

      <div className="grid min-w-0 overflow-hidden rounded-[1.5rem] border border-ink/[0.07] bg-white lg:h-[calc(100dvh-17rem)] lg:min-h-[32rem] lg:grid-cols-[19rem_1fr]">
        <aside
          className={cn(
            'flex min-h-0 min-w-0 flex-col border-ink/[0.07] lg:border-r',
            mobileThread ? 'hidden lg:flex' : 'flex',
          )}
        >
          <div className="border-b border-ink/[0.07] p-3">
            <div className="relative">
              <Search className="pointer-events-none absolute left-3 top-1/2 size-3.5 -translate-y-1/2 text-ink-soft" />
              <input
                value={query}
                onChange={(e) => setQuery(e.target.value)}
                placeholder="Rechercher une conversation"
                aria-label="Rechercher une conversation"
                className="h-9 w-full rounded-full bg-cream pl-9 pr-3 text-[11.5px] placeholder:text-ink-soft/70 focus:outline-none"
              />
            </div>
          </div>

          <div className="flex-1 overflow-y-auto">
            {filtered.length === 0 && !listError && (
              <p role="status" className="p-6 text-center text-[11.5px] text-ink-soft">
                {listLoading ? 'Chargement des conversations…' : query.trim()
                  ? 'Aucun résultat pour cette recherche.' : 'Aucune conversation pour le moment.'}
              </p>
            )}
            {filtered.map((conversation) => (
              <button
                key={conversation.id}
                type="button"
                onClick={() => selectConversation(conversation.id)}
                aria-current={activeId === conversation.id ? 'true' : undefined}
                className={cn(
                  'flex w-full items-start gap-3 border-b border-ink/[0.04] px-3.5 py-3.5 text-left transition',
                  activeId === conversation.id ? 'bg-cream' : 'hover:bg-cream/50',
                )}
              >
                <div className="relative shrink-0">
                  <ConversationAvatar image={conversation.avatar} />
                  {Boolean(conversation.unread) && (
                    <span className="absolute -right-0.5 -top-0.5 grid h-4 min-w-4 place-items-center rounded-full bg-clay px-1 text-[8px] font-bold text-ink">
                      <span aria-hidden="true">{(conversation.unread ?? 0) > 99 ? '99+' : conversation.unread}</span>
                      <span className="sr-only">{conversation.unread} non lu(s)</span>
                    </span>
                  )}
                </div>
                <div className="min-w-0 flex-1">
                  <div className="flex items-baseline justify-between gap-2">
                    <p className="truncate text-[12px] font-semibold">{conversation.name}</p>
                    <span className="shrink-0 text-[9px] text-ink-soft">{conversation.lastAt}</span>
                  </div>
                  <p className="mt-0.5 truncate text-[9.5px] font-medium uppercase tracking-[0.06em] text-clay-deep">
                    {conversation.topic}
                  </p>
                  <p className="mt-1 truncate text-[10.5px] text-ink-soft">{conversation.preview}</p>
                </div>
              </button>
            ))}
            {listError && (
              <div className="px-4 pt-4 text-[11.5px]">
                <p role="status" className="text-rust">{listError}</p>
                <button type="button" className="btn-ghost btn-sm mt-2" onClick={() => setListRetry((current) => current + 1)}>
                  Réessayer
                </button>
              </div>
            )}
          </div>
          {activeHousing && (
            <div className="border-t border-ink/[0.07] p-3">
              <div className="flex items-center gap-2 rounded-xl bg-cream p-2.5">
                <ShieldCheck className="size-4 shrink-0 text-sage" />
                <p className="text-[9px] leading-relaxed text-ink-soft">
                  Ne paie jamais avant une visite. Signale toute demande suspecte.
                </p>
              </div>
            </div>
          )}
        </aside>

        <section className={cn('min-h-0 min-w-0 flex-col', mobileThread ? 'flex' : 'hidden lg:flex')}>
          {activeTransport ? (
            <TransportThread
              key={activeTransport.id}
              conversation={activeTransport}
              openedOnMobile={mobileThread}
              onBack={showInbox}
              onMessage={updateTransportPreview}
            />
          ) : activeHousing ? (
            <ChatThread
              conversationId={activeHousing.id}
              name={activeHousing.name}
              topic={activeHousing.listing}
              avatar={activeHousing.avatar}
              messages={activeHousing.messages}
              onBack={showInbox}
              onSend={(text) => sendHousingMessage(activeHousing.id, text)}
            />
          ) : (
            <>
              {mobileThread && <div className="px-4 pt-3 lg:hidden"><BackToInbox onClick={showInbox} /></div>}
              <div className="grid flex-1 place-items-center p-8 text-center text-sm text-ink-soft">
                <div className="space-y-3">
                  <p role="status">{noThreadMessage}</p>
                  {hasContact && contactFailure?.key === contactKey && (
                    <button type="button" className="btn-ghost btn-sm" onClick={() => setContactRetry((current) => current + 1)}>
                      Réessayer
                    </button>
                  )}
                </div>
              </div>
            </>
          )}
        </section>
      </div>
    </>
  )
}

function TransportThread({
  conversation,
  openedOnMobile,
  onBack,
  onMessage,
}: {
  conversation: TransportChatSummary
  openedOnMobile: boolean
  onBack: () => void
  onMessage: (id: string, message: TransportChatMessage) => void
}) {
  const [messages, setMessages] = useState<TransportChatMessage[]>([])
  const [loading, setLoading] = useState(true)
  const [loadError, setLoadError] = useState<string | null>(null)
  const [loadRetry, setLoadRetry] = useState(0)
  const messageRevision = useRef(0)
  const readThrough = useRef<string | undefined>(undefined)
  const markingRead = useRef(false)
  const { id } = conversation

  useEffect(() => pollConversation(async (signal) => {
    const revision = messageRevision.current
    try {
      const received = await getTransportMessages(id, signal)
      if (signal.aborted) return
      if (revision === messageRevision.current) setMessages(received)
      setLoadError(null)
    } catch (error) {
      if (signal.aborted) return
      setLoadError(errorMessage(error, 'Impossible de charger les messages.'))
    } finally {
      if (!signal.aborted) setLoading(false)
    }
  }, 3000), [id, loadRetry])

  useEffect(() => {
    const lastIncoming = messages.reduce<string | undefined>((latest, message) => message.mine ? latest : message.id, undefined)
    if (!lastIncoming) return
    const desktop = window.matchMedia('(min-width: 64rem)')

    function readVisibleMessages() {
      if (!lastIncoming || document.hidden || !document.hasFocus() || (!openedOnMobile && !desktop.matches)
          || markingRead.current || readThrough.current === lastIncoming) return
      markingRead.current = true
      void markTransportMessagesRead(id, lastIncoming)
        .then(() => { readThrough.current = lastIncoming })
        .catch(() => { /* The next message refresh retries the read receipt. */ })
        .finally(() => { markingRead.current = false })
    }

    readVisibleMessages()
    desktop.addEventListener('change', readVisibleMessages)
    window.addEventListener('focus', readVisibleMessages)
    document.addEventListener('visibilitychange', readVisibleMessages)
    return () => {
      desktop.removeEventListener('change', readVisibleMessages)
      window.removeEventListener('focus', readVisibleMessages)
      document.removeEventListener('visibilitychange', readVisibleMessages)
    }
  }, [id, messages, openedOnMobile])

  return (
    <ChatThread
      conversationId={id}
      transport
      name={conversation.name}
      topic={transportTopic}
      messages={messages.map((message) => ({
        id: message.id,
        text: message.text,
        from: message.mine ? 'me' : 'them',
        at: formatMessageDate(message.createdAt),
      }))}
      loading={loading}
      loadError={loadError}
      onRetry={() => setLoadRetry((current) => current + 1)}
      onBack={onBack}
      onSend={async (text) => {
        const message = await sendTransportMessage(id, text)
        messageRevision.current += 1
        setMessages((current) => current.some((entry) => entry.id === message.id) ? current : [...current, message])
        onMessage(id, message)
      }}
    />
  )
}

function BackToInbox({ onClick }: { onClick: () => void }) {
  return (
    <button
      type="button"
      onClick={onClick}
      className="grid size-8 place-items-center rounded-full bg-cream lg:hidden"
      aria-label="Retour aux conversations"
    >
      <ArrowLeft className="size-4" />
    </button>
  )
}

function ConversationAvatar({ image }: { image?: string }) {
  return image
    ? <img src={image} alt="" className="size-10 shrink-0 rounded-full object-cover" />
    : (
      <span className="grid size-10 shrink-0 place-items-center rounded-full bg-cream-deep text-clay-deep">
        <Truck aria-hidden="true" className="size-4" />
      </span>
    )
}

function ChatThread({
  conversationId,
  name,
  topic,
  avatar,
  messages,
  transport,
  loading,
  loadError,
  onRetry,
  onBack,
  onSend,
}: {
  conversationId: string
  name: string
  topic: string
  avatar?: string
  messages: Conversation['messages']
  transport?: boolean
  loading?: boolean
  loadError?: string | null
  onRetry?: () => void
  onBack: () => void
  onSend: (text: string) => void | Promise<void>
}) {
  const { toast } = useToast()
  const [draft, setDraft] = useState('')
  const [sending, setSending] = useState(false)
  const formRef = useRef<HTMLFormElement>(null)
  const inFlight = useRef(false)
  const endRef = useRef<HTMLDivElement>(null)

  useEffect(() => {
    endRef.current?.scrollIntoView({ block: transport ? 'nearest' : 'end' })
  }, [conversationId, messages.length, transport])

  async function send() {
    const text = draft.trim()
    if (!text || inFlight.current) return

    inFlight.current = true
    setSending(true)
    try {
      await onSend(text)
      setDraft((current) => current === draft ? '' : current)
      toast('Message envoyé', 'success')
    } catch (error) {
      toast(errorMessage(error, 'Impossible d’envoyer le message. Réessaie.'), 'error')
    } finally {
      inFlight.current = false
      setSending(false)
    }
  }

  return (
    <>
      <header className="flex items-center gap-3 border-b border-ink/[0.07] px-4 py-3">
        <BackToInbox onClick={onBack} />
        <ConversationAvatar image={avatar} />
        <div className="min-w-0 flex-1">
          <p className="flex items-center gap-1.5 text-[12.5px] font-semibold">
            {name}
            {!transport && <ShieldCheck className="size-3.5 text-sage" />}
          </p>
          {transport ? (
            <p className="truncate text-[9.5px] text-ink-soft">{topic}</p>
          ) : (
            <Link to="/logements" className="block truncate text-[9.5px] text-ink-soft transition hover:text-clay-deep">
              {topic}
            </Link>
          )}
        </div>
        {!transport && (
          <button
            type="button"
            onClick={() => toast('Options de conversation', 'info')}
            className="grid size-8 place-items-center rounded-full text-ink-soft transition hover:bg-cream hover:text-ink"
            aria-label="Options"
          >
            <MoreHorizontal className="size-4" />
          </button>
        )}
      </header>

      <div
        role="log"
        aria-label="Messages de la conversation"
        className="min-h-[16rem] max-h-[55dvh] flex-1 space-y-3 overflow-y-auto bg-[#faf8f3] px-4 py-5 lg:max-h-none"
      >
        {!transport && (
          <div className="mx-auto mb-4 flex max-w-md items-start gap-2 rounded-xl border border-ink/[0.06] bg-white px-3 py-2">
            <Info className="mt-0.5 size-3.5 shrink-0 text-ink-soft" />
            <p className="text-[9.5px] leading-relaxed text-ink-soft">
              Cette conversation est liée à l’annonce « {topic} ». Les coordonnées sont
              masquées tant que la visite n’est pas confirmée.
            </p>
          </div>
        )}
        {loadError && (
          <div className="text-center text-[11.5px]">
            <p role="status" className="text-rust">{loadError}</p>
            {onRetry && <button type="button" className="btn-ghost btn-sm mt-2" onClick={onRetry}>Réessayer</button>}
          </div>
        )}
        {messages.length === 0 && !loadError && (
          <p role="status" className="text-center text-[11.5px] text-ink-soft">
            {loading ? 'Chargement des messages…' : 'Aucun message pour le moment.'}
          </p>
        )}
        {messages.map((message) => (
          <div
            key={message.id}
            className={cn('flex', message.from === 'me' ? 'justify-end' : 'justify-start')}
          >
            <div
              className={cn(
                'min-w-0 max-w-[80%] rounded-2xl px-3.5 py-2.5 sm:max-w-[65%]',
                message.from === 'me'
                  ? 'rounded-br-md bg-ink text-cream'
                  : 'rounded-bl-md border border-ink/[0.06] bg-white text-ink',
              )}
            >
              <p className="whitespace-pre-wrap break-words text-[12px] leading-relaxed">{message.text}</p>
              <p
                className={cn(
                  'mt-1 text-right text-[8.5px]',
                  message.from === 'me' ? 'text-cream/40' : 'text-ink-soft',
                )}
              >
                {message.at}
              </p>
            </div>
          </div>
        ))}
        <div ref={endRef} />
      </div>

      <form
        ref={formRef}
        onSubmit={(event) => {
          event.preventDefault()
          void send()
        }}
        className="border-t border-ink/[0.07] p-3"
      >
        <div className="flex items-end gap-2 rounded-2xl border border-ink/10 bg-white p-1.5 focus-within:border-clay">
          {!transport && (
            <button
              type="button"
              onClick={() => toast('Pièce jointe — prototype', 'info')}
              className="grid size-8 shrink-0 place-items-center rounded-full text-ink-soft transition hover:bg-cream hover:text-ink"
              aria-label="Joindre un fichier"
            >
              <Paperclip className="size-4" />
            </button>
          )}
          <textarea
            value={draft}
            onChange={(event) => setDraft(event.target.value)}
            onKeyDown={(event) => {
              if (event.key === 'Enter' && !event.shiftKey && !event.nativeEvent.isComposing) {
                event.preventDefault()
                formRef.current?.requestSubmit()
              }
            }}
            rows={1}
            maxLength={transport ? maxTransportMessageLength : undefined}
            placeholder="Écris ton message…"
            aria-label="Ton message"
            className="max-h-24 min-h-8 min-w-0 flex-1 resize-none bg-transparent px-2 py-1.5 text-[12px] placeholder:text-ink-soft/70 focus:outline-none"
          />
          {!transport && (
            <button
              type="button"
              onClick={() => toast('Réactions — prototype', 'info')}
              className="grid size-8 shrink-0 place-items-center rounded-full text-ink-soft transition hover:bg-cream hover:text-ink"
              aria-label="Ajouter un emoji"
            >
              <Smile className="size-4" />
            </button>
          )}
          <button
            type="submit"
            disabled={!draft.trim() || sending}
            className="grid size-8 shrink-0 place-items-center rounded-full bg-clay text-ink transition hover:bg-ink hover:text-cream disabled:opacity-40"
            aria-label="Envoyer"
          >
            <Send className="size-4" />
          </button>
        </div>
        <p className="mt-1.5 flex items-center gap-1 px-1 text-[8.5px] text-ink-soft">
          <MessageSquare className="size-2.5" />
          {sending ? 'Envoi du message…' : 'Entrée pour envoyer · Maj + Entrée pour un saut de ligne'}
        </p>
      </form>
    </>
  )
}
