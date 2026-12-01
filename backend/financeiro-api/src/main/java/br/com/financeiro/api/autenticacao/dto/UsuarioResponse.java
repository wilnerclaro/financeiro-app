package br.com.financeiro.api.autenticacao.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

public record UsuarioResponse(
    UUID id,
    String nome,
    String email,
    @Schema(
            description =
                "Falso enquanto a pessoa não abriu o link de confirmação enviado no cadastro.")
        boolean emailConfirmado) {}
