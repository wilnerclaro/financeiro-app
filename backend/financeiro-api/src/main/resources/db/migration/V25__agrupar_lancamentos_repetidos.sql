ALTER TABLE lancamentos_financeiros ADD COLUMN repeticao_id UUID;

CREATE INDEX idx_lancamentos_financeiros_repeticao
    ON lancamentos_financeiros (repeticao_id)
    WHERE repeticao_id IS NOT NULL;
