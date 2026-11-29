-- Datasets e conexões (RFC-001, seção 8; RFC-002). Dataset de tenant em "dataset", com tenant_id;
-- dataset da plataforma em "platform_dataset", sem tenant_id e gravado só por PLATFORM_ADMIN
-- (constituição, invariante de segurança 1).

create table dataset (
    tenant_id  varchar(100) not null,
    key        varchar(100) not null,
    definition text         not null,
    updated_at timestamptz  not null,
    updated_by varchar(200) not null,
    constraint pk_dataset primary key (tenant_id, key)
);

create table platform_dataset (
    key        varchar(100) not null,
    definition text         not null,
    updated_at timestamptz  not null,
    updated_by varchar(200) not null,
    constraint pk_platform_dataset primary key (key)
);

-- A senha fica só cifrada (secret_key_id + secret_ciphertext), pelo SecretCipher.
create table connection (
    tenant_id         varchar(100)  not null,
    key               varchar(100)  not null,
    jdbc_url          varchar(2000) not null,
    username          varchar(200)  not null,
    secret_key_id     varchar(100),
    secret_ciphertext text,
    updated_at        timestamptz   not null,
    updated_by        varchar(200)  not null,
    constraint pk_connection primary key (tenant_id, key),
    constraint ck_connection_secret check ((secret_key_id is null) = (secret_ciphertext is null))
);
