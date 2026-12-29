import { useEffect, useState } from 'react'
import { Loader2 } from 'lucide-react'
import { Modal } from '@/components/Modal'
import { createDemandeColoc, type AnnonceColoc } from '@/lib/colocation'
import { useToast } from '@/lib/toast'

/** Envoi d'une demande de colocation à l'auteur de l'annonce. */
export function ColocationRequestModal({
  annonce,
  onClose,
  onSent,
}: {
  annonce: AnnonceColoc | null
  onClose: () => void
  onSent: () => void
}) {
  const { toast } = useToast()
  const [message, setMessage] = useState('')
  const [sending, setSending] = useState(false)

  useEffect(() => {
    if (annonce) setMessage('')
  }, [annonce])

  const submit = async (event: React.FormEvent) => {
    event.preventDefault()
    if (!annonce) return
    if (!message.trim()) {
      toast('Écris un message pour te présenter.', 'error')
      return
    }
    setSending(true)
    try {
      await createDemandeColoc(annonce, message.trim())
      toast('Demande envoyée')
      onSent()
    } catch (error) {
      toast(error instanceof Error ? error.message : "Impossible d'envoyer la demande", 'error')
    } finally {
      setSending(false)
    }
  }

  return (
    <Modal open={Boolean(annonce)} onClose={onClose} title="Envoyer une demande" closeDisabled={sending}>
      <form onSubmit={submit} className="space-y-4">
        <p className="break-words text-[13px] text-ink-soft">
          Pour l'annonce <strong className="text-ink">{annonce?.titre}</strong>
        </p>
        <label className="block">
          <span className="field-label">Ton message *</span>
          <textarea
            value={message}
            onChange={(e) => setMessage(e.target.value)}
            required
            rows={5}
            maxLength={1000}
            placeholder="Présente-toi : tes études, ta date d'arrivée, tes habitudes…"
            className="field h-auto py-3"
          />
        </label>
        <button type="submit" disabled={sending} className="btn-primary w-full">
          {sending && <Loader2 className="size-4 animate-spin" />}
          Envoyer la demande
        </button>
      </form>
    </Modal>
  )
}
