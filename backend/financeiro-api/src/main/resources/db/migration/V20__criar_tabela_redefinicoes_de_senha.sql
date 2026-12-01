CREATE TABLE redefinicoes_de_senha (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    usuario_id UUID NOT NULL,
    token_hash VARCHAR(64) NOT NULL,
    expira_em TIMESTAMPTZ NOT NULL,
    encerrada_em TIMESTAMPTZ,
    criado_em TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    atualizado_em TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_redefinicoes_de_senha_usuario FOREIGN KEY (usuario_id) REFERENCES usuarios (id),
    CONSTRAINT uk_redefinicoes_de_senha_token_hash UNIQUE (token_hash)
);

CREATE INDEX idx_redefinicoes_de_senha_usuario_pendentes
    ON redefinicoes_de_senha (usuario_id)
    WHERE encerrada_em IS NULL;

CREATE TRIGGER trg_redefinicoes_de_senha_definir_atualizado_em
    BEFORE UPDATE ON redefinicoes_de_senha
    FOR EACH ROW
    EXECUTE FUNCTION definir_atualizado_em();
