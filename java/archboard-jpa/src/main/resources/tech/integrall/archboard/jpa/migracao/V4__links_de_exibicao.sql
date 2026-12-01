-- Links de exibição de telão (ADR-024). O token não é guardado: só o hash SHA-256 (hexadecimal), único.
-- Os atributos de escopo fixos ficam em JSON. Chave começa por tenant_id, como toda tabela de tenant.
create table display_link (
    tenant_id    varchar(100) not null,
    id           varchar(100) not null,
    dashboard_id varchar(100) not null,
    release_id   varchar(100) not null,
    name         varchar(100) not null,
    token_hash   char(64)     not null,
    attributes   text         not null,
    expires_at   timestamptz  not null,
    created_at   timestamptz  not null,
    created_by   varchar(200) not null,
    revoked_at   timestamptz,
    revoked_by   varchar(200),
    last_used_at timestamptz,
    constraint pk_display_link primary key (tenant_id, id),
    constraint uq_display_link_token unique (token_hash)
);

create index ix_display_link_release on display_link (tenant_id, release_id);
