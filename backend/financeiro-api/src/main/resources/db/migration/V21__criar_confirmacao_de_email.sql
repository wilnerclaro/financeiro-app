ALTER TABLE usuarios ADD COLUMN email_confirmado_em TIMESTAMPTZ;

UPDATE usuarios SET email_confirmado_em = criado_em;

CREATE TABLE confirmacoes_de_email (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    usuario_id UUID NOT NULL,
    token_hash VARCHAR(64) NOT NULL,
    expira_em TIMESTAMPTZ NOT NULL,
    encerrada_em TIMESTAMPTZ,
    criado_em TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    atualizado_em TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_confirmacoes_de_email_usuario FOREIGN KEY (usuario_id) REFERENCES usuarios (id),
    CONSTRAINT uk_confirmacoes_de_email_token_hash UNIQUE (token_hash)
);

CREATE INDEX idx_confirmacoes_de_email_usuario_pendentes
    ON confirmacoes_de_email (usuario_id)
    WHERE encerrada_em IS NULL;

CREATE TRIGGER trg_confirmacoes_de_email_definir_atualizado_em
    BEFORE UPDATE ON confirmacoes_de_email
    FOR EACH ROW
    EXECUTE FUNCTION definir_atualizado_em();
