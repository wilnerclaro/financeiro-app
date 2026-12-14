package br.com.financeiro.api.minhaconta.dto;

import br.com.financeiro.api.lancamentofinanceiro.enums.StatusLancamentoFinanceiro;
import br.com.financeiro.api.lancamentofinanceiro.enums.TipoLancamentoFinanceiro;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record LancamentoExportado(
    UUID id,
    UUID contaId,
    UUID categoriaId,
    String descricao,
    TipoLancamentoFinanceiro tipo,
    BigDecimal valor,
    LocalDate dataCompetencia,
    LocalDate dataVencimento,
    LocalDate dataPagamento,
    LocalDate dataCompra,
    StatusLancamentoFinanceiro status,
    String observacao) {}
