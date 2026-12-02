package br.com.financeiro.api.conta.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

@Schema(
    description =
        "Cartão de crédito do mesmo banco, ligado à conta. Ele vira uma conta do tipo cartão"
            + " chamada \"Cartão <nome da conta>\", que paga a fatura por esta conta.")
public record CartaoDaContaRequest(
    @NotNull(message = "O dia de fechamento do cartão é obrigatório.")
        @Min(value = 1, message = "O dia de fechamento deve estar entre 1 e 28.")
        @Max(value = 28, message = "O dia de fechamento deve estar entre 1 e 28.")
        Integer diaFechamento,
    @NotNull(message = "O dia de vencimento do cartão é obrigatório.")
        @Min(value = 1, message = "O dia de vencimento deve estar entre 1 e 28.")
        @Max(value = 28, message = "O dia de vencimento deve estar entre 1 e 28.")
        Integer diaVencimento) {}
