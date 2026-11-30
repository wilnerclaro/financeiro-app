package br.com.financeiro.api.lancamentofinanceiro.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record LancarRendimentoRequest(
    @Schema(description = "Conta do tipo INVESTIMENTO que rendeu.")
        @NotNull(message = "A conta é obrigatória.")
        UUID contaId,
    @Schema(description = "Categoria de receita passiva do rendimento, como Rendimento caixinha.")
        @NotNull(message = "A categoria é obrigatória.")
        UUID categoriaId,
    @Schema(
            description =
                "Saldo que o banco mostra hoje; a diferença para o saldo atual é o rendimento.")
        @NotNull(message = "O saldo informado é obrigatório.")
        @Digits(
            integer = 17,
            fraction = 2,
            message =
                "O saldo informado deve ter no máximo 17 dígitos inteiros e 2 casas decimais.")
        BigDecimal saldoInformado,
    @Schema(description = "Dia do rendimento; vira competência, vencimento e pagamento.")
        @NotNull(message = "A data é obrigatória.")
        LocalDate data) {}
