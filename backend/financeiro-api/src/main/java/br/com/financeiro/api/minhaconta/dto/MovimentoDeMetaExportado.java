package br.com.financeiro.api.minhaconta.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record MovimentoDeMetaExportado(
    UUID metaId, Integer ano, Integer mes, BigDecimal aporte, BigDecimal juros) {}
