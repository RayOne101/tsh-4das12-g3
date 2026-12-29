CREATE TABLE IF NOT EXISTS transporter_profiles (
    id UUID PRIMARY KEY,
    owner_subject VARCHAR(255) NOT NULL UNIQUE CHECK (TRIM(owner_subject) <> ''),
    name VARCHAR(100) NOT NULL CHECK (TRIM(name) <> ''),
    phone VARCHAR(12) NOT NULL CHECK (REGEXP_LIKE(phone, '^[+]216[0-9]{8}$')),
    city VARCHAR(80) NOT NULL CHECK (TRIM(city) <> ''),
    zones VARCHAR(200) NOT NULL CHECK (TRIM(zones) <> ''),
    vehicle VARCHAR(80) NOT NULL CHECK (TRIM(vehicle) <> ''),
    capacity NUMERIC NOT NULL CHECK (capacity BETWEEN 0.01 AND 9999.99 AND capacity = ROUND(capacity, 2)),
    base_rate NUMERIC NOT NULL CHECK (base_rate BETWEEN 0.001 AND 999999.999 AND base_rate = ROUND(base_rate, 3)),
    availability VARCHAR(120) NOT NULL CHECK (TRIM(availability) <> ''),
    helper_included BOOLEAN NOT NULL,
    description VARCHAR(500) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE IF NOT EXISTS transport_requests (
    id UUID PRIMARY KEY,
    student_subject VARCHAR(255) NOT NULL,
    student_name VARCHAR(255) NOT NULL,
    transporter_id UUID REFERENCES transporter_profiles(id),
    from_city VARCHAR(100) NOT NULL,
    to_city VARCHAR(100) NOT NULL,
    trip_date DATE NOT NULL,
    trip_time TIME,
    volume_description VARCHAR(400) NOT NULL,
    budget NUMERIC(11, 2) CHECK (budget >= 0),
    notes VARCHAR(1000),
    revision INTEGER NOT NULL DEFAULT 0,
    status VARCHAR(10) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'BOOKED')),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS transport_offers (
    id UUID PRIMARY KEY,
    request_id UUID NOT NULL REFERENCES transport_requests(id),
    transporter_id UUID NOT NULL REFERENCES transporter_profiles(id),
    price NUMERIC(11, 2) NOT NULL CHECK (price >= 0),
    notes VARCHAR(1000),
    status VARCHAR(10) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'ACCEPTED', 'CLOSED')),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS transport_bookings (
    id UUID PRIMARY KEY,
    student_subject VARCHAR(255) NOT NULL,
    student_name VARCHAR(255) NOT NULL,
    transporter_id UUID NOT NULL REFERENCES transporter_profiles(id),
    offer_id UUID UNIQUE REFERENCES transport_offers(id),
    from_city VARCHAR(100) NOT NULL,
    to_city VARCHAR(100) NOT NULL,
    trip_date DATE NOT NULL,
    trip_time TIME,
    volume_description VARCHAR(400) NOT NULL,
    notes VARCHAR(1000),
    status VARCHAR(10) NOT NULL DEFAULT 'BOOKED' CHECK (status IN ('BOOKED', 'CANCELLED')),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

ALTER TABLE transport_requests ADD COLUMN IF NOT EXISTS revision INTEGER NOT NULL DEFAULT 0;
ALTER TABLE transport_requests ADD COLUMN IF NOT EXISTS trip_time TIME;
ALTER TABLE transport_requests ADD COLUMN IF NOT EXISTS google_maps_url VARCHAR(2048);
ALTER TABLE transport_requests ADD COLUMN IF NOT EXISTS furniture_photos_data TEXT NOT NULL DEFAULT '';
ALTER TABLE transport_offers DROP CONSTRAINT IF EXISTS transport_offers_request_id_transporter_id_key;
ALTER TABLE transport_bookings ADD COLUMN IF NOT EXISTS status VARCHAR(10) NOT NULL DEFAULT 'BOOKED'
    CHECK (status IN ('BOOKED', 'CANCELLED'));
ALTER TABLE transport_bookings ADD COLUMN IF NOT EXISTS trip_time TIME;
ALTER TABLE transport_bookings ADD COLUMN IF NOT EXISTS google_maps_url VARCHAR(2048);
ALTER TABLE transport_bookings ADD COLUMN IF NOT EXISTS furniture_photos_data TEXT NOT NULL DEFAULT '';
ALTER TABLE transport_bookings ADD COLUMN IF NOT EXISTS payment_method VARCHAR(6)
    CHECK (payment_method IN ('CASH', 'STRIPE'));
ALTER TABLE transport_bookings ADD COLUMN IF NOT EXISTS payment_status VARCHAR(8)
    CHECK (payment_status IN ('CASH_DUE', 'PAID'));
ALTER TABLE transport_bookings ADD COLUMN IF NOT EXISTS amount NUMERIC(13, 3);

CREATE TABLE IF NOT EXISTS transport_checkouts (
    id UUID NOT NULL,
    student_subject VARCHAR(255) NOT NULL,
    input_fingerprint VARCHAR(64) NOT NULL,
    method VARCHAR(6) NOT NULL CHECK (method IN ('CASH', 'STRIPE')),
    status VARCHAR(9) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'PAID', 'CASH_DUE', 'CANCELLED')),
    customer_name VARCHAR(255),
    transporter_id UUID,
    request_id UUID,
    offer_id UUID,
    from_city VARCHAR(100),
    to_city VARCHAR(100),
    trip_date DATE,
    trip_time TIME,
    volume VARCHAR(400),
    notes VARCHAR(1000),
    google_maps_url VARCHAR(2048),
    furniture_photos_data TEXT,
    amount NUMERIC(13, 3),
    stripe_intent_id VARCHAR(255) UNIQUE,
    stripe_amount_minor BIGINT,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    PRIMARY KEY (student_subject, id)
);

CREATE INDEX IF NOT EXISTS transport_checkouts_by_slot
    ON transport_checkouts (transporter_id, trip_date, trip_time, status);
CREATE INDEX IF NOT EXISTS transport_checkouts_by_request ON transport_checkouts (request_id, status);
CREATE INDEX IF NOT EXISTS transport_checkouts_by_expiry ON transport_checkouts (status, expires_at);

CREATE TABLE IF NOT EXISTS transport_slots (
    transporter_id UUID NOT NULL REFERENCES transporter_profiles(id),
    slot_date DATE NOT NULL,
    slot_time TIME NOT NULL,
    PRIMARY KEY (transporter_id, slot_date, slot_time)
);

CREATE INDEX IF NOT EXISTS transport_requests_by_student ON transport_requests (student_subject);
CREATE INDEX IF NOT EXISTS transport_offers_by_request_status ON transport_offers (request_id, transporter_id, status);
CREATE INDEX IF NOT EXISTS transport_offers_by_transporter ON transport_offers (transporter_id);
CREATE INDEX IF NOT EXISTS transport_bookings_by_student ON transport_bookings (student_subject);
CREATE INDEX IF NOT EXISTS transport_bookings_by_transporter ON transport_bookings (transporter_id);
CREATE INDEX IF NOT EXISTS transport_bookings_by_transporter_date
    ON transport_bookings (transporter_id, trip_date, status, trip_time);

CREATE TABLE IF NOT EXISTS transport_conversations (
    id UUID PRIMARY KEY,
    student_subject VARCHAR(255) NOT NULL,
    student_name VARCHAR(255) NOT NULL,
    transporter_id UUID NOT NULL REFERENCES transporter_profiles(id),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (student_subject, transporter_id)
);

CREATE TABLE IF NOT EXISTS transport_messages (
    id UUID PRIMARY KEY,
    conversation_id UUID NOT NULL REFERENCES transport_conversations(id),
    sender_subject VARCHAR(255) NOT NULL,
    text VARCHAR(2000) NOT NULL CHECK (TRIM(text) <> ''),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS transport_conversations_by_transporter
    ON transport_conversations (transporter_id);
CREATE INDEX IF NOT EXISTS transport_messages_by_conversation
    ON transport_messages (conversation_id, created_at, id);

CREATE TABLE IF NOT EXISTS transport_notifications (
    id UUID PRIMARY KEY,
    recipient_subject VARCHAR(255) NOT NULL,
    event_type VARCHAR(16) NOT NULL CHECK (event_type IN ('NEW_BOOKING', 'NEW_QUOTE')),
    target_id UUID NOT NULL,
    source_id UUID NOT NULL,
    actor_name VARCHAR(255) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    read_at TIMESTAMP WITH TIME ZONE,
    UNIQUE (recipient_subject, event_type, source_id)
);

CREATE INDEX IF NOT EXISTS transport_notifications_by_recipient_created
    ON transport_notifications (recipient_subject, created_at DESC, id DESC);
CREATE INDEX IF NOT EXISTS transport_notifications_by_recipient_read
    ON transport_notifications (recipient_subject, read_at);

CREATE TABLE IF NOT EXISTS transport_conversation_reads (
    conversation_id UUID NOT NULL REFERENCES transport_conversations(id) ON DELETE CASCADE,
    reader_subject VARCHAR(255) NOT NULL,
    last_read_at TIMESTAMP WITH TIME ZONE NOT NULL,
    last_read_message_id UUID NOT NULL,
    PRIMARY KEY (conversation_id, reader_subject)
);

CREATE TABLE IF NOT EXISTS transport_event_outbox (
    sequence_number BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    event_key UUID NOT NULL,
    payload TEXT NOT NULL
);
