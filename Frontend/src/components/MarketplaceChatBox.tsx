import { useCallback, useEffect, useState } from 'react'
import { Loader2, MessageCircle, RefreshCw, Send } from 'lucide-react'
import {
  envoyerMessageMeuble,
  listConversationMeuble,
  type MessageMeuble,
} from '@/lib/api'
import { marketplaceErrorMessage } from '@/lib/marketplace'
import { useToast } from '@/lib/toast'
import { cn } from '@/lib/utils'

interface MarketplaceChatBoxProps {
  annonceId: string
  annonceTitre: string
  interlocuteurId?: string
  interlocuteurNom: string
  currentUserId: string | null
  placeholder?: string
  onMessageSent?: () => void
}

export function MarketplaceChatBox({
  annonceId,
  annonceTitre,
  interlocuteurId,
  interlocuteurNom,
  currentUserId,
  placeholder,
  onMessageSent,
}: MarketplaceChatBoxProps) {
  const { toast } = useToast()
  const [messages, setMessages] = useState<MessageMeuble[]>([])
  const [loading, setLoading] = useState(false)
  const [sending, setSending] = useState(false)
  const [contenu, setContenu] = useState('')

  const load = useCallback(async () => {
    setLoading(true)
    try {
      const list = await listConversationMeuble(annonceId, interlocuteurId)
      setMessages(list)
    } catch (err) {
      toast(
        marketplaceErrorMessage(err, 'Impossible de charger la discussion.'),
        'error',
      )
    } finally {
      setLoading(false)
    }
  }, [annonceId, interlocuteurId, toast])

  useEffect(() => {
    load()
  }, [load])

  const handleSend = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!contenu.trim()) return
    setSending(true)
    try {
      const sent = await envoyerMessageMeuble(annonceId, {
        destinataireId: interlocuteurId,
        destinataireNom: interlocuteurNom,
        contenu: contenu.trim(),
      })
      setMessages((prev) => [...prev, sent])
      setContenu('')
      onMessageSent?.()
    } catch (err) {
      toast(
        marketplaceErrorMessage(err, "Impossible d'envoyer le message."),
        'error',
      )
    } finally {
      setSending(false)
    }
  }

  return (
    <div className="rounded-2xl border border-ink/[0.08] bg-white">
      <div className="flex items-center justify-between gap-2 border-b border-ink/[0.06] px-3.5 py-2.5">
        <div className="min-w-0">
          <p className="flex items-center gap-1.5 text-[12px] font-semibold text-ink">
            <MessageCircle className="size-3.5 text-clay-deep" />
            Discussion avec {interlocuteurNom}
          </p>
          <p className="truncate text-[10.5px] text-ink-soft">{annonceTitre}</p>
        </div>
        <button
          type="button"
          onClick={load}
          disabled={loading}
          title="Actualiser"
          className="grid size-7 place-items-center rounded-full text-ink-soft transition hover:bg-cream hover:text-ink"
        >
          <RefreshCw className={cn('size-3.5', loading && 'animate-spin')} />
        </button>
      </div>

      <div className="max-h-56 space-y-2 overflow-y-auto bg-cream/35 p-3">
        {loading && messages.length === 0 ? (
          <div className="flex items-center justify-center gap-2 py-6 text-[12px] text-ink-soft">
            <Loader2 className="size-3.5 animate-spin" />
            Chargement des messages...
          </div>
        ) : messages.length === 0 ? (
          <p className="py-5 text-center text-[11.5px] text-ink-soft">
            Aucun message pour le moment. Démarre la discussion ci-dessous !
          </p>
        ) : (
          messages.map((m) => {
            const mine = Boolean(currentUserId) && m.expediteurId === currentUserId
            return (
              <div
                key={m.id}
                className={cn('flex flex-col', mine ? 'items-end' : 'items-start')}
              >
                <div
                  className={cn(
                    'max-w-[85%] rounded-2xl px-3 py-2 text-[12px] leading-snug',
                    mine
                      ? 'rounded-br-sm bg-ink text-cream'
                      : 'rounded-bl-sm border border-ink/[0.08] bg-white text-ink',
                  )}
                >
                  <p className="text-[10px] font-semibold opacity-70">{m.expediteurNom}</p>
                  <p className="mt-0.5 whitespace-pre-wrap">{m.contenu}</p>
                </div>
                <span className="mt-0.5 px-1 text-[9.5px] text-ink-soft">
                  {new Date(m.dateEnvoi).toLocaleTimeString('fr-FR', {
                    hour: '2-digit',
                    minute: '2-digit',
                  })}
                </span>
              </div>
            )
          })
        )}
      </div>

      <form onSubmit={handleSend} className="flex items-center gap-2 border-t border-ink/[0.06] p-2.5">
        <input
          value={contenu}
          onChange={(e) => setContenu(e.target.value)}
          maxLength={1000}
          placeholder={placeholder ?? `Écrire à ${interlocuteurNom}...`}
          className="field flex-1 !py-2 text-[12px]"
        />
        <button
          type="submit"
          disabled={sending || !contenu.trim()}
          className="inline-flex shrink-0 items-center gap-1 rounded-xl bg-clay px-3 py-2 text-[12px] font-semibold text-white transition hover:bg-clay-deep disabled:opacity-50"
        >
          {sending ? <Loader2 className="size-3.5 animate-spin" /> : <Send className="size-3.5" />}
          Envoyer
        </button>
      </form>
    </div>
  )
}
