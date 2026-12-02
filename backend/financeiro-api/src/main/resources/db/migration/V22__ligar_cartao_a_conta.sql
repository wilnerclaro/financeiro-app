ALTER TABLE contas ADD COLUMN conta_pagamento_id UUID NULL;

ALTER TABLE contas ADD CONSTRAINT fk_contas_conta_pagamento
    FOREIGN KEY (conta_pagamento_id) REFERENCES contas (id);

ALTER TABLE contas ADD CONSTRAINT ck_contas_conta_pagamento
    CHECK (
        conta_pagamento_id IS NULL
        OR (tipo = 'CARTAO_CREDITO' AND conta_pagamento_id <> id)
    );

CREATE UNIQUE INDEX uk_contas_cartao_ativo_por_conta
    ON contas (conta_pagamento_id)
    WHERE conta_pagamento_id IS NOT NULL AND ativa;
