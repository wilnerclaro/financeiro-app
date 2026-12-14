package br.com.financeiro.api.minhaconta.dto;

import br.com.financeiro.api.conta.enums.TipoConta;
import java.math.BigDecimal;
import java.util.UUID;

public record ContaExportada(
    UUID id,
    String nome,
    TipoConta tipo,
    BigDecimal saldoInicial,
    BigDecimal saldoAtual,
    Boolean ativa,
    Integer diaFechamento,
    Integer diaVencimento,
    UUID contaPagamentoId) {}
