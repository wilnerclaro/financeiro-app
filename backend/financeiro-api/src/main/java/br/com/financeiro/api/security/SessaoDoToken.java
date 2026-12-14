package br.com.financeiro.api.security;

import java.util.UUID;

public record SessaoDoToken(UUID usuarioId, UUID sessaoId) {}
