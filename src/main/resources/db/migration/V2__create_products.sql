

CREATE TABLE products(
    id          BIGINT      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    sku         VARCHAR(32)     NOT NULL    UNIQUE,
    name        VARCHAR(120)    NOT NULL,
    description TEXT,
    price       NUMERIC(10,2)   NOT NULL    CHECK (price >= 0),
    unit        VARCHAR(16)     NOT NULL    CHECK(unit IN ('PIECE', 'KG','LITRE')),
    active      BOOLEAN         NOT NULL    DEFAULT TRUE,
    created_at  TIMESTAMPTZ     NOT NULL,
    updated_at  TIMESTAMPTZ     NOT NULL
);