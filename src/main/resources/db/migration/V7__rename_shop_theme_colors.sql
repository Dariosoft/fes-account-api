ALTER TABLE shop_themes
    RENAME COLUMN header_border TO background_color;

ALTER TABLE shop_themes
    RENAME COLUMN accent_color TO highlight_color;

ALTER TABLE shop_themes
    RENAME COLUMN component_border TO card_color;
