package br.com.financeiro.api.minhaconta.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record MetaExportada(
    UUID id,
    String nome,
    BigDecimal valorNecessario,
    BigDecimal investimentoInicial,
    Boolean ativa) {}
