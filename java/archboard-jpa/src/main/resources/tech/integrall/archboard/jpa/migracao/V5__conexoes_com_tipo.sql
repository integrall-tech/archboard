-- Conexões com tipo (ADR-025, item 3): jdbc, http, websocket ou mqtt. As existentes são JDBC.
-- url guarda a URL JDBC, a URL base HTTP, a URL WebSocket ou o endereço do broker, sempre sem credencial.
-- secret_name é o nome do cabeçalho secreto em HTTP e WebSocket; o valor fica cifrado, como a senha.
alter table connection rename column jdbc_url to url;
alter table connection add column kind varchar(20) not null default 'jdbc';
alter table connection alter column kind drop default;
alter table connection alter column username drop not null;
alter table connection add column secret_name varchar(100);
alter table connection add constraint ck_connection_kind check (kind in ('jdbc', 'http', 'websocket', 'mqtt'));
