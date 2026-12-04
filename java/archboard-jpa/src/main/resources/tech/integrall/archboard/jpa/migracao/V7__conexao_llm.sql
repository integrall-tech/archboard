-- Conexão llm: chave do provedor de modelo do assistente, por tenant (ADR-026, adendo de 03/12/2026).
alter table connection drop constraint ck_connection_kind;
alter table connection add constraint ck_connection_kind check (kind in ('jdbc', 'http', 'websocket', 'mqtt', 'llm'));
