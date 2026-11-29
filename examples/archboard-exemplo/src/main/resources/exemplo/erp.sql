-- Dados do ERP de exemplo, derivados de prototype/fixtures.json. Só para o exemplo: em produção, o
-- ERP é do hospedeiro e o ArchBoard só lê.
drop schema if exists erp cascade;
create schema erp;
create table erp.vendedor (tenant_id text not null, id text not null, nome text not null, primary key (tenant_id, id));
create table erp.pedido (tenant_id text not null, vendedor_id text not null, filial text not null, familia text not null, data date not null, valor numeric(14,2) not null);
insert into erp.vendedor values
  ('aurora', 'v1', 'Ana Prado'),
  ('aurora', 'v2', 'Bruno Tavares'),
  ('aurora', 'v3', 'Carla Nunes'),
  ('aurora', 'v4', 'Diego Rocha'),
  ('aurora', 'v5', 'Elisa Moraes'),
  ('aurora', 'v6', 'Fábio Lins'),
  ('aurora', 'v99', 'Demais vendedores'),
  ('boreal', 'v1', 'Zeca Boreal'),
  ('boreal', 'v2', 'Lia Boreal');
insert into erp.pedido values
  ('aurora', 'v1', 'mga', 'Bebidas', '2026-11-15', 184320),
  ('aurora', 'v2', 'ldb', 'Bebidas', '2026-11-16', 171905),
  ('aurora', 'v3', 'mga', 'Bebidas', '2026-11-17', 80437),
  ('aurora', 'v3', 'ldb', 'Frios', '2026-11-18', 78003),
  ('aurora', 'v4', 'mga', 'Frios', '2026-11-19', 142310),
  ('aurora', 'v5', 'ldb', 'Frios', '2026-11-20', 75076),
  ('aurora', 'v5', 'mga', 'Mercearia', '2026-11-21', 56199),
  ('aurora', 'v6', 'ldb', 'Mercearia', '2026-11-22', 118960),
  ('aurora', 'v99', 'mga', 'Mercearia', '2026-11-23', 94544),
  ('aurora', 'v99', 'ldb', 'Limpeza', '2026-11-24', 154116),
  ('aurora', 'v99', 'mga', 'Congelados', '2026-11-25', 128430),
  ('boreal', 'v1', 'mga', 'Bebidas', '2026-11-16', 12000),
  ('boreal', 'v1', 'mga', 'Frios', '2026-11-17', 8000),
  ('boreal', 'v2', 'ldb', 'Bebidas', '2026-11-18', 5000);
