-- Parâmetros de tenant (RFC-005, seção 3; ADR-015). Uma linha por chave alterada pelo tenant; sem
-- linha, vale o padrão da instalação ou o do catálogo. O valor é o JSON do tipo da chave.

create table tenant_setting (
    tenant_id  varchar(100) not null,
    key        varchar(200) not null,
    value      jsonb        not null,
    updated_at timestamptz  not null,
    updated_by varchar(200) not null,
    constraint pk_tenant_setting primary key (tenant_id, key)
);
