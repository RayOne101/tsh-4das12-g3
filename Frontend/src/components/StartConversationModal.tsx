import { useState } from 'react'
import { Modal } from '@/components/Modal'

export interface StartConversationModalProps {
  open: boolean
  onClose: () => void
  recipientName: string
  topic: string
  reference?: string
  placeholder?: string
  submitting?: boolean
  onSend: (message: string) => Promise<void> | void
}

/**
 * Popup unifié pour démarrer une première conversation (style HousingDetail "Écrire à Amel").
 * Affiche le sujet/référence de l'échange une seule fois à l'ouverture.
 */
export function StartConversationModal({
  open,
  onClose,
  recipientName,
  topic,
  reference,
  placeholder = 'Bonjour, je suis intéressé(e) et j’aimerais savoir si...',
  submitting = false,
  onSend,
}: StartConversationModalProps) {
  const [message, setMessage] = useState('')

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault()
    const text = message.trim()
    if (!text || submitting) return
    await onSend(text)
    setMessage('')
    onClose()
  }

  return (
    <Modal open={open} onClose={onClose} title={`Écrire à ${recipientName}`} closeDisabled={submitting}>
      <form onSubmit={handleSubmit} className="space-y-4">
        <p className="text-[13px] leading-relaxed text-ink-soft">
          Ta question part directement dans la messagerie TSH. Les échanges hors plateforme sont déconseillés.
        </p>

        <div className="rounded-2xl bg-white px-4 py-3.5">
          <p className="text-[13.5px] font-semibold text-ink">{topic}</p>
          {reference && <p className="mt-0.5 text-[12px] text-ink-soft">{reference}</p>}
        </div>

        <textarea
          required
          rows={4}
          value={message}
          onChange={(e) => setMessage(e.target.value)}
          placeholder={placeholder}
          className="w-full resize-y rounded-2xl border border-ink/10 bg-white px-4 py-3 text-[13.5px] text-ink placeholder:text-ink-soft/70 focus:border-clay focus:outline-none"
        />

        <div className="flex items-center gap-3 pt-1">
          <button type="submit" disabled={!message.trim() || submitting} className="btn-primary flex-1 justify-center">
            {submitting ? 'Envoi…' : 'Envoyer'}
          </button>
          <button type="button" onClick={onClose} disabled={submitting} className="btn-ghost">
            Annuler
          </button>
        </div>
      </form>
    </Modal>
  )
}
