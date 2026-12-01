package br.com.financeiro.api.autenticacao.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ConfirmarEmailRequest(
    @Schema(description = "Código que veio no link do e-mail, depois de #token=")
        @NotBlank(message = "O link está incompleto. Abra de novo o link do e-mail.")
        @Size(max = 100, message = "O link está incompleto. Abra de novo o link do e-mail.")
        String token) {}
