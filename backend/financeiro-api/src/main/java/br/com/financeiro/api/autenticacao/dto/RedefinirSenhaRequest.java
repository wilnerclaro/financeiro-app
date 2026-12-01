package br.com.financeiro.api.autenticacao.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RedefinirSenhaRequest(
    @Schema(description = "Código que veio no link do e-mail, depois de #token=")
        @NotBlank(message = "O link está incompleto. Abra de novo o link do e-mail.")
        @Size(max = 100, message = "O link está incompleto. Abra de novo o link do e-mail.")
        String token,
    @NotBlank(message = "A senha é obrigatória.")
        @Size(min = 8, max = 72, message = "A senha deve ter entre 8 e 72 caracteres.")
        @Pattern(
            regexp = "^(?=.*\\p{L})(?=.*\\d).*$",
            message = "A senha deve ter ao menos uma letra e um número.")
        String senha) {}
