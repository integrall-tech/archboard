-- Templates do tenant (RFC-004, seção 4; add-templates-packages-server, B.1). Painel sem id, na versão do esquema em
-- que foi gravado (migra na leitura), com nome, categoria e miniatura gerada no navegador. Sem dados nem segredo.
create table dashboard_template (
    tenant_id  varchar(100) not null,
    id         varchar(100) not null,
    name       varchar(100) not null,
    category   varchar(100),
    document   text         not null,
    thumbnail  bytea,
    created_at timestamptz  not null,
    created_by varchar(200),
    constraint pk_dashboard_template primary key (tenant_id, id)
);

create index ix_dashboard_template_created on dashboard_template (tenant_id, created_at);
