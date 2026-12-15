package br.com.financeiro.api.lancamentofinanceiro.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;

public record PagarLancamentoFinanceiroRequest(
    @NotNull(message = "A data de pagamento é obrigatória.") LocalDate dataPagamento,
    @Schema(
            description =
                "Valor pago de fato, para conta que varia todo mês (luz, água). Vazio mantém o"
                    + " valor lançado.")
        @DecimalMin(value = "0.01", message = "O valor deve ser maior que zero.")
        @Digits(
            integer = 17,
            fraction = 2,
            message = "O valor deve ter no máximo 17 dígitos inteiros e 2 casas decimais.")
        BigDecimal valor) {}
