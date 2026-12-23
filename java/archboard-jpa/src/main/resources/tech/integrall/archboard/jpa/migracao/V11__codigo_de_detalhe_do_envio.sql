-- Código de detalhe do histórico de envios: o código que a página de desenho informou, como widget.needs-config
-- (ADR-031, adendo de 22/12/2026, item 4; pacote complete-scheduled-delivery).
alter table dashboard_delivery add column detail_code varchar(100);
