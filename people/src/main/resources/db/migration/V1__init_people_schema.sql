CREATE TABLE people (
    id UUID PRIMARY KEY,
    full_name VARCHAR(200) NOT NULL,
    cpf_hash VARCHAR(128) NOT NULL UNIQUE,
    birth_date DATE NOT NULL,
    is_minor BOOLEAN NOT NULL DEFAULT FALSE,
    guardian_person_id UUID REFERENCES people(id),
    status VARCHAR(32) NOT NULL,
    anonymized_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    created_by VARCHAR(128) NOT NULL,
    updated_by VARCHAR(128) NOT NULL
);

CREATE INDEX idx_people_status ON people (status);

CREATE TABLE consents (
    id UUID PRIMARY KEY,
    person_id UUID NOT NULL REFERENCES people(id),
    purpose VARCHAR(100) NOT NULL,
    legal_basis VARCHAR(64) NOT NULL,
    granted BOOLEAN NOT NULL,
    guardian_verified BOOLEAN NOT NULL DEFAULT FALSE,
    granted_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ,
    created_by VARCHAR(128) NOT NULL
);

CREATE INDEX idx_consents_person_purpose ON consents (person_id, purpose);

CREATE TABLE anonymization_requests (
    id UUID PRIMARY KEY,
    person_id UUID NOT NULL REFERENCES people(id),
    subject_hash VARCHAR(128) NOT NULL,
    status VARCHAR(32) NOT NULL,
    contact_points_propagated BOOLEAN NOT NULL DEFAULT FALSE,
    requested_at TIMESTAMPTZ NOT NULL,
    completed_at TIMESTAMPTZ,
    requested_by VARCHAR(128) NOT NULL
);

CREATE TABLE audit_trail (
    id UUID PRIMARY KEY,
    event_type VARCHAR(100) NOT NULL,
    person_id UUID NOT NULL,
    subject_hash VARCHAR(128) NOT NULL,
    actor_id VARCHAR(128) NOT NULL,
    metadata JSONB NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_audit_trail_person ON audit_trail (person_id, occurred_at);

CREATE TABLE journey_telemetry_events (
    id UUID PRIMARY KEY,
    person_id UUID NOT NULL,
    client_id VARCHAR(100) NOT NULL,
    journey_type VARCHAR(64) NOT NULL,
    channel VARCHAR(64) NOT NULL,
    variant_name VARCHAR(64) NOT NULL,
    execution_mode VARCHAR(64) NOT NULL,
    duration_ms BIGINT NOT NULL,
    outcome VARCHAR(32) NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_journey_telemetry_variant ON journey_telemetry_events (journey_type, variant_name, occurred_at);

-- Spring Modulith JPA Outbox tables (sem PII)
CREATE TABLE event_publication (
    id UUID PRIMARY KEY,
    listener_id VARCHAR(512) NOT NULL,
    event_type VARCHAR(512) NOT NULL,
    serialized_event TEXT NOT NULL,
    publication_date TIMESTAMPTZ NOT NULL,
    completion_date TIMESTAMPTZ,
    status VARCHAR(32),
    completion_attempts INT NOT NULL DEFAULT 0,
    last_resubmission_date TIMESTAMPTZ
);

CREATE INDEX idx_event_publication_serialized ON event_publication (completion_date);
