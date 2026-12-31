CREATE TABLE addresses (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES accounts (id),
    label VARCHAR(80),
    street VARCHAR(120) NOT NULL,
    number VARCHAR(20) NOT NULL,
    locality VARCHAR(120) NOT NULL,
    postal_code VARCHAR(10) NOT NULL,
    province VARCHAR(120) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX addresses_account_created_idx ON addresses (account_id, created_at DESC);

CREATE TABLE shop_specs (
    id UUID PRIMARY KEY,
    shop_id UUID NOT NULL UNIQUE REFERENCES shops (id),
    whatsapp_phone VARCHAR(20),
    contact_email VARCHAR(320) NOT NULL,
    contact_method VARCHAR(20) NOT NULL DEFAULT 'email'
);
CREATE INDEX shop_specs_shop_id_idx ON shop_specs (shop_id);

INSERT INTO shop_specs (id, shop_id, whatsapp_phone, contact_email, contact_method)
SELECT gen_random_uuid(), s.id, NULL, a.email, 'email'
FROM shops s
JOIN accounts a ON a.id = s.account_id;

ALTER TABLE accounts DROP COLUMN phone;
