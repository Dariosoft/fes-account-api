CREATE TABLE shop_themes (
    id UUID PRIMARY KEY,
    shop_id UUID NOT NULL UNIQUE REFERENCES shops (id) ON DELETE CASCADE,
    header_background VARCHAR(7) NOT NULL,
    header_border VARCHAR(7) NOT NULL,
    primary_color VARCHAR(7) NOT NULL,
    accent_color VARCHAR(7) NOT NULL,
    component_border VARCHAR(7) NOT NULL
);

INSERT INTO shop_themes (
    id,
    shop_id,
    header_background,
    header_border,
    primary_color,
    accent_color,
    component_border
)
SELECT
    gen_random_uuid(),
    id,
    '#f8f6f3',
    '#3f3a35',
    '#5b544e',
    '#bd7228',
    '#d9d3cd'
FROM shops;

ALTER TABLE shops
    ADD COLUMN logo_object_key VARCHAR(255);
