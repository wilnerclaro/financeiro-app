package br.com.financeiro.api.orcamento.service;

import br.com.financeiro.api.orcamento.dto.AlertasDoOrcamentoResponse;
import br.com.financeiro.api.orcamento.dto.AlertasDoOrcamentoResponse.Alerta;
import br.com.financeiro.api.orcamento.dto.PrevistoRealizadoResponse;
import br.com.financeiro.api.orcamento.dto.PrevistoRealizadoResponse.Grupo;
import br.com.financeiro.api.orcamento.dto.PrevistoRealizadoResponse.Item;
import br.com.financeiro.api.orcamento.dto.PrevistoRealizadoResponse.Valores;
import br.com.financeiro.api.orcamento.enums.NivelDoAlerta;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AlertaDoOrcamentoService {

  private static final BigDecimal PERCENTUAL_DE_ALERTA_DO_PREVISTO = new BigDecimal("0.9000");

  private final OrcamentoService orcamentoService;

  @Transactional(readOnly = true)
  public AlertasDoOrcamentoResponse listar(UUID usuarioId, int ano, int mes) {
    return listarDoRelatorio(orcamentoService.previstoRealizado(usuarioId, ano, mes));
  }

  @Transactional(readOnly = true)
  public AlertasDoOrcamentoResponse listarDoRelatorio(PrevistoRealizadoResponse relatorio) {
    List<Alerta> alertas = new ArrayList<>();
    for (Grupo grupo : relatorio.despesas().grupos()) {
      if (grupo.subitens().isEmpty()) {
        alertaSeChegouAoLimite(grupo.categoriaId(), grupo.nome(), null, grupo.valores())
            .ifPresent(alertas::add);
      }
      for (Item item : grupo.subitens()) {
        alertaSeChegouAoLimite(item.categoriaId(), item.nome(), grupo.nome(), item.valores())
            .ifPresent(alertas::add);
      }
    }
    alertas.sort(Comparator.comparing(Alerta::percentualRealizado).reversed());
    return new AlertasDoOrcamentoResponse(
        relatorio.ano(), relatorio.mes(), PERCENTUAL_DE_ALERTA_DO_PREVISTO, alertas);
  }

  private static boolean chegouAoLimiteDoAlerta(Valores valores) {
    return valores.previsto().signum() > 0
        && valores.percentualRealizado().compareTo(PERCENTUAL_DE_ALERTA_DO_PREVISTO) >= 0;
  }

  private static Optional<Alerta> alertaSeChegouAoLimite(
      UUID categoriaId, String nome, String grupo, Valores valores) {
    if (!chegouAoLimiteDoAlerta(valores)) {
      return Optional.empty();
    }
    NivelDoAlerta nivel =
        valores.desvio().signum() > 0 ? NivelDoAlerta.ACIMA_DO_PREVISTO : NivelDoAlerta.NO_LIMITE;
    return Optional.of(
        new Alerta(
            categoriaId,
            nome,
            grupo,
            nivel,
            valores.previsto(),
            valores.realizado(),
            valores.desvio(),
            valores.percentualRealizado()));
  }
}
