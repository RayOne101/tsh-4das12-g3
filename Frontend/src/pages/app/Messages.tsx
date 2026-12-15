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
import { ApiError } from '@/lib/api'
import { useAuth, type Session } from '@/lib/auth'
import { conversations as seed, type Conversation } from '@/lib/data'
import { useToast } from '@/lib/toast'
import {
  getTransportMessages,
  listTransportConversations,
  maxTransportMessageLength,
  openTransportConversation,
  sendTransportMessage,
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
  unread: number
  lastAt: string
  preview: string
}

function formatMessageDate(value: string | null) {
  if (!value) return ''
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? '' : messageDate.format(date)
}

function errorMessage(error: unknown, fallback: string) {
  return error instanceof ApiError && error.message ? error.message : fallback
}

function pollConversation(load: (signal: AbortSignal) => Promise<void>, interval: number) {
  const request = new AbortController()
  let timer: number | undefined

  async function refresh() {
    await load(request.signal)
    if (!request.signal.aborted) timer = window.setTimeout(refresh, interval)
  }

  void refresh()
  return () => {
    request.abort()
    window.clearTimeout(timer)
  }
}

export function Messages() {
  const { session } = useAuth()
  return session ? <MessagesInbox key={session.email} session={session} /> : null
}

function MessagesInbox({ session }: { session: Session }) {
  const [params, setParams] = useSearchParams()
  const [housingConversations, setHousingConversations] = useState<Conversation[]>(seed)
  const [activeHousingId, setActiveHousingId] = useState(seed[0]?.id)
  const [housingThreadOpen, setHousingThreadOpen] = useState(false)
  const [transportConversations, setTransportConversations] = useState<TransportChatSummary[]>([])
  const [listLoading, setListLoading] = useState(true)
  const [listError, setListError] = useState<string | null>(null)
  const [contactFailure, setContactFailure] = useState<{ key: string; message: string }>()
  const [query, setQuery] = useState('')

  const requestedId = params.get('conversation')
  const contactId = params.get('contactId')
  const contactKind = contactKinds.find((kind) => kind === params.get('contact'))
  const hasContact = params.has('contact') || params.has('contactId')
  const contactKey = `${contactKind}:${contactId}`
  const contactError = hasContact && (!contactKind || !contactId)
    ? 'Ce lien de conversation est incomplet.'
    : contactFailure?.key === contactKey ? contactFailure.message : null
  const mobileThread = hasContact || Boolean(requestedId) || housingThreadOpen
  const activeId = hasContact ? null : requestedId ?? activeHousingId
  const activeTransport = transportConversations.find(({ id }) => id === activeId)
  const activeHousing = housingConversations.find(({ id }) => id === activeId)

  useEffect(() => pollConversation(async (signal) => {
    try {
      const conversations = await listTransportConversations(session, signal)
      if (signal.aborted) return
      // La liste peut arriver après l’ouverture d’une nouvelle conversation.
      setTransportConversations((current) => {
        const receivedIds = new Set(conversations.map(({ id }) => id))
        return [...conversations, ...current.filter(({ id }) => !receivedIds.has(id))]
      })
      setListError(null)
    } catch {
      if (signal.aborted) return
      setListError('Impossible de charger les conversations de déménagement.')
    } finally {
      if (!signal.aborted) setListLoading(false)
    }
  }, 5000), [session])

  useEffect(() => {
    if (!contactKind || !contactId) return
    const request = new AbortController()
    setContactFailure(undefined)
    void openTransportConversation(session, contactKind, contactId, request.signal)
      .then((conversation) => {
        if (request.signal.aborted) return
        setTransportConversations((current) => [
          conversation,
          ...current.filter(({ id }) => id !== conversation.id),
        ])
        setParams({ conversation: conversation.id }, { replace: true })
      })
      .catch((error: unknown) => {
        if (request.signal.aborted) return
        setContactFailure({
          key: contactKey,
          message: errorMessage(error, 'Impossible d’ouvrir cette conversation.'),
        })
      })
    return () => request.abort()
  }, [contactId, contactKey, contactKind, session, setParams])

  function selectConversation(id: string) {
    if (!housingConversations.some((conversation) => conversation.id === id)) {
      setHousingThreadOpen(false)
      setParams({ conversation: id })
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
    setTransportConversations((current) => current.map((conversation) => conversation.id === id
      ? { ...conversation, lastAt: message.createdAt, lastMessage: message.text }
      : conversation))
  }

  const inbox: InboxEntry[] = [
    ...housingConversations.map((conversation) => ({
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
      unread: 0,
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
      : listError ?? (requestedId ? 'Cette conversation est introuvable.' : 'Sélectionne une conversation.')

  function showInbox() {
    setHousingThreadOpen(false)
    if (hasContact || requestedId) setParams({}, { replace: true })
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
            {filtered.length === 0 && (
              <p role="status" className="p-6 text-center text-[11.5px] text-ink-soft">
                {listLoading ? 'Chargement des conversations…' : 'Aucune conversation trouvée.'}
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
                  {conversation.unread > 0 && (
                    <span className="absolute -right-0.5 -top-0.5 grid size-4 place-items-center rounded-full bg-clay text-[8px] font-bold text-ink">
                      {conversation.unread}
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
            {listError && <p role="status" className="px-4 pt-4 text-[11.5px] text-rust">{listError}</p>}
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
              session={session}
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
              <div role="status" className="grid flex-1 place-items-center p-8 text-center text-sm text-ink-soft">
                {noThreadMessage}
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
  session,
  onBack,
  onMessage,
}: {
  conversation: TransportChatSummary
  session: Session
  onBack: () => void
  onMessage: (id: string, message: TransportChatMessage) => void
}) {
  const [messages, setMessages] = useState<TransportChatMessage[]>([])
  const [loading, setLoading] = useState(true)
  const [loadError, setLoadError] = useState<string | null>(null)
  const { id } = conversation

  useEffect(() => pollConversation(async (signal) => {
    try {
      const received = await getTransportMessages(session, id, signal)
      if (signal.aborted) return
      // Un envoi peut se terminer pendant la récupération des messages.
      setMessages((current) => {
        const receivedIds = new Set(received.map((message) => message.id))
        return [...received, ...current.filter((message) => !receivedIds.has(message.id))]
      })
      setLoadError(null)
    } catch (error) {
      if (signal.aborted) return
      setLoadError(errorMessage(error, 'Impossible de charger les messages.'))
    } finally {
      if (!signal.aborted) setLoading(false)
    }
  }, 3000), [id, session])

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
      onBack={onBack}
      onSend={async (text) => {
        const message = await sendTransportMessage(session, id, text)
        setMessages((current) => current.some(({ id }) => id === message.id) ? current : [...current, message])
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
        {loadError && <p role="status" className="text-center text-[11.5px] text-rust">{loadError}</p>}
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
