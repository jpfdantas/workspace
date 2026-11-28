CREATE TABLE addresses (
    id UUID PRIMARY KEY,
    person_id UUID NOT NULL,
    postal_code VARCHAR(8) NOT NULL,
    street VARCHAR(200) NOT NULL,
    number VARCHAR(32) NOT NULL,
    complement VARCHAR(100),
    neighborhood VARCHAR(120) NOT NULL,
    city VARCHAR(120) NOT NULL,
    state CHAR(2) NOT NULL,
    country CHAR(2) NOT NULL DEFAULT 'BR',
    status VARCHAR(32) NOT NULL,
    anonymized_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    created_by VARCHAR(128) NOT NULL,
    actor_id VARCHAR(128)
);

CREATE INDEX idx_addresses_person_id ON addresses (person_id);
CREATE INDEX idx_addresses_postal_code ON addresses (postal_code);

CREATE TABLE phones (
    id UUID PRIMARY KEY,
    person_id UUID NOT NULL,
    e164_number VARCHAR(20) NOT NULL,
    channel VARCHAR(32) NOT NULL,
    verified BOOLEAN NOT NULL DEFAULT FALSE,
    status VARCHAR(32) NOT NULL,
    anonymized_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    created_by VARCHAR(128) NOT NULL,
    actor_id VARCHAR(128)
);

CREATE INDEX idx_phones_person_id ON phones (person_id);

CREATE TABLE emails (
    id UUID PRIMARY KEY,
    person_id UUID NOT NULL,
    email_address VARCHAR(254) NOT NULL,
    verified BOOLEAN NOT NULL DEFAULT FALSE,
    status VARCHAR(32) NOT NULL,
    anonymized_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    created_by VARCHAR(128) NOT NULL,
    actor_id VARCHAR(128)
);

CREATE INDEX idx_emails_person_id ON emails (person_id);
