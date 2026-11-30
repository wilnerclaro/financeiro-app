package br.com.financeiro.api.orcamento.dto;

import br.com.financeiro.api.orcamento.enums.NivelDoAlerta;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record AlertasDoOrcamentoResponse(
    Integer ano,
    Integer mes,
    @Schema(
            description =
                "Fração do previsto a partir da qual a categoria entra no aviso (0.9 = 90%).",
            example = "0.9000")
        BigDecimal percentualDeAlerta,
    @Schema(description = "Categorias de despesa no limite ou acima, da mais usada para a menos.")
        List<Alerta> alertas) {

  public record Alerta(
      UUID categoriaId,
      String nome,
      @Schema(description = "Nome do grupo quando a categoria é subcategoria.") String grupo,
      @Schema(
              description =
                  "NO_LIMITE: usou a partir do percentual de alerta até 100%. "
                      + "ACIMA_DO_PREVISTO: passou do previsto.")
          NivelDoAlerta nivel,
      BigDecimal previsto,
      BigDecimal realizado,
      @Schema(description = "Realizado menos previsto; positivo quando passou.") BigDecimal desvio,
      @Schema(description = "Realizado / previsto, fração (1.0 = 100%).")
          BigDecimal percentualRealizado) {}
}
