CREATE TABLE IF NOT EXISTS communication_transport_events (
    event_id UUID PRIMARY KEY,
    event_type VARCHAR(40) NOT NULL,
    occurred_at TIMESTAMP WITH TIME ZONE NOT NULL,
    request_id UUID,
    offer_id UUID,
    booking_id UUID,
    transporter_id UUID
);

create table if not exists conversations (
    id uuid primary key, premier uuid not null, second_membre uuid not null,
    check (premier <> second_membre)
);
create table if not exists messages (
    id uuid primary key, conversation_id uuid not null references conversations(id),
    auteur_id uuid not null, contenu varchar(4000) not null, date_envoi timestamp with time zone not null
);
create index if not exists messages_historique on messages(conversation_id, date_envoi);
create table if not exists notifications (
    id uuid primary key, message_id uuid not null unique references messages(id),
    destinataire_id uuid not null, lue boolean not null default false
);
create index if not exists notifications_destinataire on notifications(destinataire_id);
