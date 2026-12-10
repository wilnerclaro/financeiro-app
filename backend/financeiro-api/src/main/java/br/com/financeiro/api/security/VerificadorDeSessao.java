package br.com.financeiro.api.security;

import java.util.UUID;

public interface VerificadorDeSessao {

  boolean estaAberta(UUID sessaoId, UUID usuarioId);
}
