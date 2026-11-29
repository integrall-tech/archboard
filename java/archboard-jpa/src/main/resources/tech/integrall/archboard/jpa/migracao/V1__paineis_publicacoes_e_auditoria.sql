-- ArchBoard, schema próprio (RFC-001, seção 8). O Flyway roda com o schema do ArchBoard como padrão,
-- por isso os nomes aqui não levam schema. Toda tabela de tenant tem tenant_id NOT NULL e chave
-- começando por ele; as chaves estrangeiras incluem o tenant, para que nenhuma linha aponte para
-- outro tenant.

create table dashboard (
    tenant_id         varchar(100) not null,
    id                varchar(100) not null,
    name              text         not null,
    -- Documento do painel guardado como recebido, com campos desconhecidos (ADR-012). text, e não
    -- jsonb, porque jsonb reordena as chaves e o armazenamento devolve o documento como gravou.
    document          text         not null,
    created_at        timestamptz  not null,
    created_by        varchar(200) not null,
    updated_at        timestamptz  not null,
    updated_by        varchar(200) not null,
    active_release_id varchar(100),
    constraint pk_dashboard primary key (tenant_id, id)
);

create index ix_dashboard_tenant_name on dashboard (tenant_id, name);

create table dashboard_version (
    tenant_id    varchar(100) not null,
    id           varchar(100) not null,
    dashboard_id varchar(100) not null,
    number       integer      not null,
    document     text         not null,
    label        text,
    created_at   timestamptz  not null,
    created_by   varchar(200) not null,
    constraint pk_dashboard_version primary key (tenant_id, id),
    constraint uq_dashboard_version_number unique (tenant_id, dashboard_id, number),
    constraint fk_dashboard_version_dashboard foreign key (tenant_id, dashboard_id)
        references dashboard (tenant_id, id) on delete cascade,
    constraint ck_dashboard_version_number check (number >= 1)
);

create table dashboard_release (
    tenant_id    varchar(100) not null,
    id           varchar(100) not null,
    dashboard_id varchar(100) not null,
    number       integer      not null,
    document     text         not null,
    datasets     text[]       not null,
    published_at timestamptz  not null,
    published_by varchar(200) not null,
    constraint pk_dashboard_release primary key (tenant_id, id),
    constraint uq_dashboard_release_number unique (tenant_id, dashboard_id, number),
    constraint fk_dashboard_release_dashboard foreign key (tenant_id, dashboard_id)
        references dashboard (tenant_id, id) on delete cascade,
    constraint ck_dashboard_release_number check (number >= 1)
);

-- Publicação ativa do painel. Ao excluir a publicação, só a coluna vira nula (PostgreSQL 15+).
alter table dashboard
    add constraint fk_dashboard_active_release foreign key (tenant_id, active_release_id)
        references dashboard_release (tenant_id, id) on delete set null (active_release_id);

create table release_target (
    tenant_id  varchar(100) not null,
    id         varchar(100) not null,
    release_id varchar(100) not null,
    slot       varchar(200),
    role       varchar(200),
    user_id    varchar(200),
    constraint pk_release_target primary key (tenant_id, id),
    constraint fk_release_target_release foreign key (tenant_id, release_id)
        references dashboard_release (tenant_id, id) on delete cascade
);

create index ix_release_target_release on release_target (tenant_id, release_id);

-- Versão e publicação são imutáveis (dashboard-model). Segunda barreira, além do código.
create function archboard_registro_imutavel() returns trigger language plpgsql as $$
begin
    raise exception 'registro imutável: %', tg_table_name using errcode = 'restrict_violation';
end;
$$;

create trigger tg_dashboard_version_imutavel before update on dashboard_version
    for each row execute function archboard_registro_imutavel();

create trigger tg_dashboard_release_imutavel before update on dashboard_release
    for each row execute function archboard_registro_imutavel();

create trigger tg_release_target_imutavel before update on release_target
    for each row execute function archboard_registro_imutavel();

create table audit_event (
    tenant_id     varchar(100) not null,
    id            varchar(100) not null,
    type          varchar(100) not null,
    user_id       varchar(200) not null,
    occurred_at   timestamptz  not null,
    resource_type varchar(100),
    resource_id   varchar(200),
    details       jsonb        not null,
    constraint pk_audit_event primary key (tenant_id, id)
);

create index ix_audit_event_tenant_time on audit_event (tenant_id, occurred_at);

-- Auditoria só cresce: a retenção (archboard.audit.retention-days) apaga, mas nada altera.
create trigger tg_audit_event_imutavel before update on audit_event
    for each row execute function archboard_registro_imutavel();
