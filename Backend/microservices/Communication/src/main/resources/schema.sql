CREATE TABLE IF NOT EXISTS communication_transport_events (
    event_id UUID PRIMARY KEY,
    event_type VARCHAR(40) NOT NULL,
    occurred_at TIMESTAMP WITH TIME ZONE NOT NULL,
    request_id UUID,
    offer_id UUID,
    booking_id UUID,
    transporter_id UUID
);
