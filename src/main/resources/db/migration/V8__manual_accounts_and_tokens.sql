ALTER TABLE accounts ALTER COLUMN google_sub DROP NOT NULL;

ALTER TABLE accounts
    ADD COLUMN first_name VARCHAR(320),
    ADD COLUMN last_name VARCHAR(80),
    ADD COLUMN phone VARCHAR(30),
    ADD COLUMN email_verified BOOLEAN NOT NULL DEFAULT FALSE;

UPDATE accounts
SET first_name = btrim(display_name),
    last_name = NULL,
    phone = NULL,
    email_verified = (google_sub IS NOT NULL);

UPDATE accounts SET email = lower(btrim(email));

ALTER TABLE accounts ALTER COLUMN first_name SET NOT NULL;
ALTER TABLE accounts DROP COLUMN display_name;

CREATE TABLE account_tokens (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES accounts (id),
    type VARCHAR(40) NOT NULL,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    return_to VARCHAR(1000) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    expires_at TIMESTAMPTZ NOT NULL,
    used_at TIMESTAMPTZ,
    invalidated_at TIMESTAMPTZ
);

CREATE INDEX account_tokens_account_type_idx ON account_tokens (account_id, type);

CREATE TABLE email_outbox (
    id UUID PRIMARY KEY,
    message_id UUID NOT NULL UNIQUE,
    template VARCHAR(40) NOT NULL,
    to_email VARCHAR(320) NOT NULL,
    action_url VARCHAR(1000),
    expires_in_minutes INTEGER NOT NULL,
    recipient_name VARCHAR(320) NOT NULL,
    routing_key VARCHAR(100) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    published_at TIMESTAMPTZ,
    attempts INTEGER NOT NULL DEFAULT 0,
    last_error VARCHAR(1000),
    next_attempt_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX email_outbox_due_idx ON email_outbox (next_attempt_at) WHERE published_at IS NULL;
