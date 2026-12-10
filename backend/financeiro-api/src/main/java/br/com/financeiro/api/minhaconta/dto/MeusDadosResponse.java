package br.com.financeiro.api.minhaconta.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

public record MeusDadosResponse(
    OffsetDateTime geradoEm,
    UsuarioExportado usuario,
    @Schema(description = "Renda passiva mensal desejada da configuração inicial.")
        BigDecimal rendaPassivaDesejada,
    List<ContaExportada> contas,
    List<CategoriaExportada> categorias,
    List<LancamentoExportado> lancamentos,
    List<TransferenciaExportada> transferencias,
    @Schema(description = "Valores previstos do orçamento, por categoria e mês.")
        List<PrevistoExportado> orcamento,
    List<MetaExportada> metas,
    List<MovimentoDeMetaExportado> movimentosDasMetas) {}
