CREATE INDEX idx_anonymization_requests_status_requested_at
    ON anonymization_requests (status, requested_at);
