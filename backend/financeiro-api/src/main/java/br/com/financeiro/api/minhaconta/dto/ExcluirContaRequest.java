package br.com.financeiro.api.minhaconta.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

public record ExcluirContaRequest(
    @Schema(description = "E-mail da conta, digitado de novo para confirmar a exclusão.")
        @NotBlank(message = "Digite o e-mail da conta para confirmar.")
        String email) {}
