package br.com.financeiro.api.minhaconta.dto;

import br.com.financeiro.api.categoria.enums.TipoCategoria;
import java.math.BigDecimal;
import java.util.UUID;

public record PrevistoExportado(
    UUID categoriaId, Integer ano, Integer mes, TipoCategoria tipo, BigDecimal valorPrevisto) {}
