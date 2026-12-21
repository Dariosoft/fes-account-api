ALTER TABLE shops ADD COLUMN public_id VARCHAR(4);
ALTER TABLE shops ADD COLUMN slug VARCHAR(80);

DO $$
DECLARE
    alphabet CONSTANT TEXT := 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789';
    reserved TEXT[] := ARRAY[
        'admin', 'api', 'accounts', 'account', 'session', 'login', 'logout',
        'shop', 'shops', 'by-account', 'image', 'panel', 'storefront', 'seller',
        'catalog', 'products', 'orders', 'cart', 'checkout', 'search'
    ];
    shop_row RECORD;
    candidate TEXT;
    generated_slug TEXT;
    position_index INTEGER;
BEGIN
    FOR shop_row IN SELECT id FROM shops LOOP
        LOOP
            candidate := '';
            FOR position_index IN 1..4 LOOP
                candidate := candidate || substr(alphabet, floor(random() * 62)::int + 1, 1);
            END LOOP;
            EXIT WHEN NOT EXISTS (SELECT 1 FROM shops WHERE public_id = candidate);
        END LOOP;
        UPDATE shops SET public_id = candidate WHERE id = shop_row.id;
    END LOOP;

    FOR shop_row IN SELECT id, name, public_id FROM shops LOOP
        generated_slug := translate(
            shop_row.name,
            'áàäâãéèëêíìïîóòöôõúùüûñçÁÀÄÂÃÉÈËÊÍÌÏÎÓÒÖÔÕÚÙÜÛÑÇ',
            'aaaaaeeeeiiiiooooouuuuncAAAAAEEEEIIIIOOOOOUUUUNC');
        generated_slug := lower(generated_slug);
        generated_slug := regexp_replace(generated_slug, '[^a-z0-9]+', '-', 'g');
        generated_slug := regexp_replace(generated_slug, '^-+|-+$', '', 'g');
        generated_slug := substring(generated_slug FROM 1 FOR 80);
        generated_slug := regexp_replace(generated_slug, '-+$', '');
        IF generated_slug = '' OR generated_slug = ANY (reserved) THEN
            generated_slug := 'shop-' || lower(shop_row.public_id);
        END IF;
        UPDATE shops SET slug = generated_slug WHERE id = shop_row.id;
    END LOOP;
END $$;

ALTER TABLE shops ALTER COLUMN public_id SET NOT NULL;
ALTER TABLE shops ALTER COLUMN slug SET NOT NULL;

CREATE UNIQUE INDEX shops_public_id_uidx ON shops (public_id);
