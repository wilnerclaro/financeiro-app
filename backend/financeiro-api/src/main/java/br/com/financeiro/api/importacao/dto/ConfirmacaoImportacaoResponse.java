package br.com.financeiro.api.importacao.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

public record ConfirmacaoImportacaoResponse(
    int importados,
    int ignorados,
    @Schema(
            description =
                "Parcelas seguintes criadas a partir das linhas \"Parcela X de Y\" da fatura, nas"
                    + " faturas dos próximos meses.")
        int parcelasFuturas,
    @Schema(description = "Total da fatura marcada como paga; vazio quando não foi paga.")
        BigDecimal faturaPaga) {}
