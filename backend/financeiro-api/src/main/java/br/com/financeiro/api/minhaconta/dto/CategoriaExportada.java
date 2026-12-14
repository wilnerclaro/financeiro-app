package br.com.financeiro.api.minhaconta.dto;

import br.com.financeiro.api.categoria.enums.FonteReceita;
import br.com.financeiro.api.categoria.enums.TipoCategoria;
import java.util.UUID;

public record CategoriaExportada(
    UUID id,
    String nome,
    TipoCategoria tipo,
    FonteReceita fonteReceita,
    UUID categoriaPaiId,
    Boolean ativa) {}
