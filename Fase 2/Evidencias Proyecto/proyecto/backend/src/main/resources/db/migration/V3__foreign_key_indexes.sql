-- Índices para las claves foráneas que aún no tenían uno.
-- PostgreSQL no los crea solo; sin ellos, los filtros por estas columnas y
-- los borrados en la tabla padre recorren la tabla completa.
CREATE INDEX idx_driver_institution_institution ON driver_institution(institution_id);
CREATE INDEX idx_guardian_institution_institution ON guardian_institution(institution_id);
CREATE INDEX idx_media_asset_owner ON media_asset(owner_id);
CREATE INDEX idx_quote_institution ON quote(institution_id);
CREATE INDEX idx_contract_guardian ON transport_contract(guardian_id);
CREATE INDEX idx_contract_driver ON transport_contract(driver_id);
CREATE INDEX idx_contract_institution ON transport_contract(institution_id);
CREATE INDEX idx_notification_quote ON notification(quote_id);
