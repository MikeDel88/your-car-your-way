CREATE TABLE IF NOT EXISTS account (
    id      UUID PRIMARY KEY,
    name    TEXT NOT NULL,
    email   TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS agency (
    id      UUID PRIMARY KEY,
    name    TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS agency_contact (
    agency_id   UUID PRIMARY KEY REFERENCES agency(id),
    email       TEXT NOT NULL,
    phone       TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS reservation (
    id          TEXT PRIMARY KEY,
    status      TEXT NOT NULL,
    start_date  TIMESTAMP NOT NULL,
    end_date    TIMESTAMP NOT NULL,
    account_id  UUID REFERENCES account(id),
    agency_id   UUID REFERENCES agency(id)
);

-- Historique des messages échangés une fois une conversation basculée en relais direct
-- (escalation "agency_live") : contrairement à la phase IA, ces messages ne survivaient pas
-- à une reconnexion avant cette table.
CREATE TABLE IF NOT EXISTS handoff_message (
    id              UUID PRIMARY KEY,
    conversation_id TEXT NOT NULL,
    author          TEXT NOT NULL,
    text            TEXT NOT NULL,
    sent_at         TIMESTAMP NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_handoff_message_conversation_id ON handoff_message (conversation_id);
