-- Agendas de envio e histórico (ADR-031). A agenda guarda os grupos (identificadores do hospedeiro) em JSON; o
-- histórico não guarda arquivo, escopo, endereços nem lista de usuários: só o resumo SHA-256 do escopo do desenho,
-- para a nova tentativa achar o mesmo desenho.
create table dashboard_schedule (
    tenant_id     varchar(100) not null,
    id            varchar(100) not null,
    dashboard_id  varchar(100) not null,
    frequency     varchar(20)  not null,
    day_of_week   varchar(20),
    day_of_month  integer,
    run_time      varchar(5)   not null,
    format        varchar(10)  not null,
    groups_json   text         not null,
    channel       varchar(100) not null,
    active        boolean      not null,
    next_run_at   timestamptz,
    created_by    varchar(200) not null,
    created_at    timestamptz  not null,
    updated_at    timestamptz  not null,
    constraint pk_dashboard_schedule primary key (tenant_id, id)
);

create index ix_dashboard_schedule_dashboard on dashboard_schedule (tenant_id, dashboard_id);
-- Verificação periódica: agendas ativas vencidas, de todos os tenants.
create index ix_dashboard_schedule_due on dashboard_schedule (next_run_at) where active;

create table dashboard_delivery (
    tenant_id      varchar(100) not null,
    id             varchar(100) not null,
    schedule_id    varchar(100) not null,
    occurrence     timestamptz  not null,
    started_at     timestamptz  not null,
    finished_at    timestamptz  not null,
    release_id     varchar(100),
    release_number integer,
    group_id       varchar(200),
    recipients     integer      not null,
    attempt        integer      not null,
    status         varchar(10)  not null,
    error_code     varchar(200),
    render_key     char(64),
    retry_at       timestamptz,
    constraint pk_dashboard_delivery primary key (tenant_id, id)
);

create index ix_dashboard_delivery_schedule on dashboard_delivery (tenant_id, schedule_id, started_at);
create index ix_dashboard_delivery_retry on dashboard_delivery (retry_at) where retry_at is not null;
create index ix_dashboard_delivery_finished on dashboard_delivery (finished_at);
