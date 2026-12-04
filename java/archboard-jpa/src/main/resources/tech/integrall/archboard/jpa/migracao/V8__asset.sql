-- Repositório de arquivos do tenant (RFC-003, seção 4; add-templates-packages-server, A.1). Imagens e fontes,
-- conferidas pelo conteúdo antes de gravar; o conteúdo fica na própria tabela, limitado por assets.max-size.
create table asset (
    tenant_id  varchar(100) not null,
    id         varchar(100) not null,
    name       varchar(200) not null,
    media_type varchar(50)  not null,
    size       bigint       not null,
    sha256     char(64)     not null,
    content    bytea        not null,
    created_at timestamptz  not null,
    created_by varchar(200),
    constraint pk_asset primary key (tenant_id, id)
);

create index ix_asset_created on asset (tenant_id, created_at);
