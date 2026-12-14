package br.com.financeiro.api.minhaconta.dto;

import br.com.financeiro.api.usuario.enums.ProvedorIdentidade;
import java.time.OffsetDateTime;
import java.util.List;

public record UsuarioExportado(
    String nome,
    String email,
    OffsetDateTime emailConfirmadoEm,
    OffsetDateTime criadoEm,
    List<ProvedorIdentidade> entraCom) {}
