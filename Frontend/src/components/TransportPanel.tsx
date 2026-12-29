import { X, type LucideIcon } from 'lucide-react'
import type { ReactNode, Ref } from 'react'
import { cn } from '@/lib/utils'

interface TransportPanelProps {
  id: string
  title: string
  icon?: LucideIcon
  children: ReactNode
  description?: string
  badge?: ReactNode
  headingRef?: Ref<HTMLHeadingElement>
  illustration?: boolean
  compact?: boolean
  onClose?: () => void
  closeDisabled?: boolean
}

export function TransportPanel({
  id, title, icon: Icon, children, description, badge, headingRef, illustration = false, compact = false, onClose, closeDisabled,
}: TransportPanelProps) {
  const titleId = `${id}-title`

  return (
    <section id={id} aria-labelledby={titleId} className="flex min-h-0 min-w-0 flex-1 flex-col overflow-hidden rounded-[1.4rem] border border-ink/8 bg-white shadow-soft">
      <header className={cn('relative isolate flex shrink-0 items-center gap-3 overflow-hidden bg-cream/55 px-4 sm:gap-4 sm:px-6 [@media(max-height:560px)]:min-h-0 [@media(max-height:560px)]:py-2', compact ? 'min-h-14 py-2' : 'min-h-18 py-3 sm:min-h-20')}>
        {Icon && (
          <div className={cn('grid shrink-0 place-items-center rounded-xl bg-gradient-to-br from-[#ffb667] to-[#d36c25] text-white [@media(max-height:500px)]:size-8', compact ? 'size-9' : 'size-11 sm:size-12')}>
            <Icon className="size-6 [@media(max-height:500px)]:size-5" aria-hidden="true" />
          </div>
        )}
        <div className={cn('relative z-10 min-w-0', illustration && (onClose ? 'lg:pr-52' : 'lg:pr-44'))}>
          <div className="flex flex-wrap items-center gap-x-3 gap-y-1.5">
            <h2 ref={headingRef} id={titleId} tabIndex={headingRef ? -1 : undefined} className="text-xl font-bold tracking-tight text-ink focus:outline-none sm:text-2xl">
              {title}
            </h2>
            {badge}
          </div>
          {description && <p className="mt-1 text-xs text-ink-soft [@media(max-height:500px)]:hidden">{description}</p>}
        </div>
        {illustration && (
          <>
            <div className="absolute -right-3 -top-9 hidden h-44 w-52 rounded-full bg-clay-soft/75 lg:block [@media(max-height:560px)]:hidden" aria-hidden="true" />
            <img
              src="/img/transport-profile-van.png"
              alt=""
              className={cn('pointer-events-none absolute bottom-1.5 hidden h-[4.5rem] w-44 object-contain object-right lg:block [@media(max-height:560px)]:hidden', onClose ? 'right-14' : 'right-4')}
            />
          </>
        )}
        {onClose && (
          <button
            type="button"
            aria-label="Fermer le formulaire"
            disabled={closeDisabled}
            onClick={onClose}
            className={cn('relative z-10 ml-auto grid size-9 shrink-0 place-items-center rounded-full border border-ink/10 bg-white text-ink-soft shadow-sm transition hover:text-ink disabled:opacity-50', illustration && 'self-start')}
          >
            <X className="size-4" aria-hidden="true" />
          </button>
        )}
      </header>
      {children}
    </section>
  )
}

export function TransportPanelBody({ label, children, bodyRef, id, compact = false }: {
  label: string
  children: ReactNode
  bodyRef?: Ref<HTMLDivElement>
  id?: string
  compact?: boolean
}) {
  return (
    <div id={id} ref={bodyRef} role="region" aria-label={label} tabIndex={0} className={cn('min-h-0 flex-1 overflow-y-auto overscroll-contain focus-visible:-outline-offset-2 sm:px-5', compact ? 'space-y-2.5 p-3' : 'space-y-4 p-4 sm:px-6')}>
      {children}
    </div>
  )
}
