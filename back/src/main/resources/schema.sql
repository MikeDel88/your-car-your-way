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
