-- DPC の点数に含めた項目。退院した月の外来では、月 1 回の点数を、もう算定したものとして数える（BR-531）
ALTER TABLE calculation_history ADD COLUMN is_dpc_bundled boolean NOT NULL DEFAULT false;
