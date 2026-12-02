import { apiFetch, USE_MOCKS } from './api'
import type { Session } from './auth'
import { canViewDemoTransportRequest, readDemoActivity, readDemoProfiles } from './transportRequests'

export type TransportContactKind = 'transporter' | 'request' | 'reservation' | 'quote'

export interface TransportChatSummary {
  id: string
  name: string
  lastMessage: string | null
  lastAt: string | null
}

export interface TransportChatMessage {
  id: string
  text: string
  createdAt: string
  mine: boolean
}

interface DemoContact {
  email: string
  name: string
}

interface DemoParticipants {
  student: DemoContact
  transporter: DemoContact
}

interface DemoMessage extends Omit<TransportChatMessage, 'mine'> {
  sender: string
}

interface DemoChat extends DemoParticipants {
  id: string
  createdAt: string
  messages: DemoMessage[]
}

const chatApi = '/transports/conversations'
const demoChatKey = 'tsh.demo.transport.conversations'
export const maxTransportMessageLength = 2000

export function transportContactPath(kind: TransportContactKind, id: string) {
  const query = new URLSearchParams({ contact: kind, contactId: id })
  return `/app/messages?${query}`
}

function unavailable() {
  return new Error('Cette conversation est indisponible.')
}

function demoParticipants(session: Session, kind: TransportContactKind, id: string): DemoParticipants {
  const profiles = readDemoProfiles()
  const ownProfile = profiles[session.email]?.profile ?? null
  const current: DemoContact = { email: session.email, name: session.name }
  let student: DemoContact
  let transporterId: string | null

  if (kind === 'transporter') {
    if (ownProfile || !session.roles.some((role) => role === 'student' || role === 'user')
      || session.roles.some((role) => role === 'owner' || role === 'transporter' || role === 'admin')) {
      throw unavailable()
    }
    const isActive = Object.values(profiles).some(({ profile }) => profile?.id === id && profile.active)
    if (!isActive) throw unavailable()
    student = current
    transporterId = id
  } else {
    const activity = readDemoActivity()
    const quote = kind === 'quote' ? activity.quotes.find((item) => item.id === id) : undefined
    const requestId = kind === 'request' ? id : quote?.requestId
    const request = requestId ? activity.requests.find((item) => item.id === requestId) : undefined
    const move = kind === 'reservation'
      ? activity.reservations.find((item) => item.id === id)
      : request
    if (!move?.studentEmail) throw unavailable()
    student = { email: move.studentEmail, name: move.studentName }
    transporterId = quote?.transporterId ?? move.transporterId

    if (kind === 'request' && request && ownProfile && student.email !== current.email) {
      const hasQuote = activity.quotes.some((item) => item.requestId === id && item.transporterId === ownProfile.id)
      if (canViewDemoTransportRequest(request, ownProfile, hasQuote)) transporterId = ownProfile.id
    }
  }

  const found = Object.entries(profiles).find(([, { profile }]) => profile?.id === transporterId)
  if (!found?.[1].profile || student.email === found[0]
    || (student.email !== current.email && found[0] !== current.email)) throw unavailable()
  return { student, transporter: { email: found[0], name: found[1].profile.name } }
}

function readDemoChats(): DemoChat[] {
  try {
    return JSON.parse(localStorage.getItem(demoChatKey) ?? '[]') as DemoChat[]
  } catch {
    return []
  }
}

function updateDemoChats<T>(update: (chats: DemoChat[]) => T, signal?: AbortSignal) {
  const write = () => {
    signal?.throwIfAborted()
    const chats = readDemoChats()
    const result = update(chats)
    localStorage.setItem(demoChatKey, JSON.stringify(chats))
    return result
  }
  // Serialise les écritures de démo si les deux comptes utilisent des onglets distincts.
  return navigator.locks ? navigator.locks.request(demoChatKey, { signal }, write) : write()
}

function participant(chat: DemoChat, email: string) {
  return chat.student.email === email || chat.transporter.email === email
}

function demoChat(chats: DemoChat[], session: Session, id: string) {
  const chat = chats.find((item) => item.id === id && participant(item, session.email))
  if (!chat) throw unavailable()
  return chat
}

function summary(chat: DemoChat, email: string): TransportChatSummary {
  const other = chat.student.email === email ? chat.transporter : chat.student
  const last = chat.messages.at(-1)
  return { id: chat.id, name: other.name, lastMessage: last?.text ?? null, lastAt: last?.createdAt ?? null }
}

function demoMessage({ id, text, createdAt, sender }: DemoMessage, email: string): TransportChatMessage {
  return { id, text, createdAt, mine: sender === email }
}

export async function listTransportConversations(session: Session, signal?: AbortSignal): Promise<TransportChatSummary[]> {
  if (!USE_MOCKS) return apiFetch<TransportChatSummary[]>(chatApi, { signal })
  signal?.throwIfAborted()
  return readDemoChats()
    .filter((chat) => participant(chat, session.email))
    .sort((a, b) => (b.messages.at(-1)?.createdAt ?? b.createdAt).localeCompare(a.messages.at(-1)?.createdAt ?? a.createdAt))
    .map((chat) => summary(chat, session.email))
}

export async function openTransportConversation(
  session: Session,
  kind: TransportContactKind,
  id: string,
  signal?: AbortSignal,
): Promise<TransportChatSummary> {
  if (!USE_MOCKS) {
    return apiFetch<TransportChatSummary>(chatApi, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ kind, id }),
      signal,
    })
  }

  const contact = demoParticipants(session, kind, id)
  return updateDemoChats((chats) => {
    let chat = chats.find(({ student, transporter }) => (
      student.email === contact.student.email && transporter.email === contact.transporter.email
    ))
    if (!chat) {
      chat = { ...contact, id: crypto.randomUUID(), createdAt: new Date().toISOString(), messages: [] }
      chats.push(chat)
    }
    return summary(chat, session.email)
  }, signal)
}

export async function getTransportMessages(session: Session, id: string, signal?: AbortSignal): Promise<TransportChatMessage[]> {
  if (!USE_MOCKS) return apiFetch<TransportChatMessage[]>(`${chatApi}/${encodeURIComponent(id)}/messages`, { signal })
  signal?.throwIfAborted()
  return demoChat(readDemoChats(), session, id).messages.map((message) => demoMessage(message, session.email))
}

export async function sendTransportMessage(session: Session, id: string, text: string): Promise<TransportChatMessage> {
  const content = text.trim()
  if (!content || content.length > maxTransportMessageLength) {
    throw new Error(`Saisis un message de 1 à ${maxTransportMessageLength} caractères.`)
  }
  if (!USE_MOCKS) {
    return apiFetch<TransportChatMessage>(`${chatApi}/${encodeURIComponent(id)}/messages`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ text: content }),
    })
  }

  return updateDemoChats((chats) => {
    const chat = demoChat(chats, session, id)
    const message = { id: crypto.randomUUID(), text: content, createdAt: new Date().toISOString(), sender: session.email }
    chat.messages.push(message)
    return demoMessage(message, session.email)
  })
}
