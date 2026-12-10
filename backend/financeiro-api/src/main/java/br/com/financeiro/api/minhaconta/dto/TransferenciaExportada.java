package br.com.financeiro.api.minhaconta.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record TransferenciaExportada(
    UUID id,
    UUID contaOrigemId,
    UUID contaDestinoId,
    BigDecimal valor,
    LocalDate dataTransferencia,
    String descricao,
    Boolean cancelada) {}
