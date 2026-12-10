package br.com.financeiro.api.lancamentofinanceiro.service;

import br.com.financeiro.api.common.exception.BusinessException;
import br.com.financeiro.api.common.exception.ResourceNotFoundException;
import br.com.financeiro.api.common.util.Dinheiro;
import br.com.financeiro.api.lancamentofinanceiro.entity.LancamentoFinanceiro;
import br.com.financeiro.api.lancamentofinanceiro.enums.StatusLancamentoFinanceiro;
import br.com.financeiro.api.lancamentofinanceiro.enums.TipoLancamentoFinanceiro;
import br.com.financeiro.api.lancamentofinanceiro.repository.LancamentoFinanceiroRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SerieDeLancamentosService {

  private static final int TAMANHO_DA_DESCRICAO = 180;
  private static final int MAXIMO_DE_MESES_REPETIDOS = 24;

  private final LancamentoFinanceiroRepository lancamentoFinanceiroRepository;

  @Transactional
  public List<LancamentoFinanceiro> lancarParcelas(LancamentoFinanceiro compra, int parcelas) {
    validarParcelamento(compra);
    List<BigDecimal> valores = Dinheiro.dividirEmParcelas(compra.getValor(), parcelas);
    if (valores.getLast().signum() == 0) {
      throw new BusinessException(
          "O valor é pequeno demais para dividir em %d parcelas.".formatted(parcelas));
    }

    List<LancamentoFinanceiro> lancamentos = new ArrayList<>();
    for (int numero = 1; numero <= parcelas; numero++) {
      LocalDate vencimento = compra.getDataVencimento().plusMonths(numero - 1L);
      LancamentoFinanceiro parcela = copiar(compra);
      parcela.setDescricao(descricaoDaParcela(compra.getDescricao(), numero, parcelas));
      parcela.setValor(valores.get(numero - 1));
      parcela.setDataCompetencia(vencimento);
      parcela.setDataVencimento(vencimento);
      lancamentos.add(parcela);
    }

    return lancamentoFinanceiroRepository.saveAllAndFlush(lancamentos);
  }

  @Transactional
  public List<LancamentoFinanceiro> repetir(LancamentoFinanceiro primeiro, YearMonth ate) {
    boolean noCartao = primeiro.getConta().ehCartaoDeCredito();
    LocalDate base = noCartao ? primeiro.getDataCompra() : primeiro.getDataCompetencia();
    long meses = ChronoUnit.MONTHS.between(YearMonth.from(base), ate);
    validarRepeticao(meses);

    primeiro.setRepeticaoId(UUID.randomUUID());
    List<LancamentoFinanceiro> lancamentos = new ArrayList<>(List.of(primeiro));
    for (long mes = 1; mes <= meses; mes++) {
      LancamentoFinanceiro repetido = copiar(primeiro);
      if (noCartao) {
        LocalDate compra = base.plusMonths(mes);
        LocalDate vencimento = primeiro.getConta().vencimentoDaFatura(compra);
        repetido.setDataCompra(compra);
        repetido.setDataCompetencia(vencimento);
        repetido.setDataVencimento(vencimento);
      } else {
        repetido.setDataCompetencia(base.plusMonths(mes));
        if (primeiro.getDataVencimento() != null) {
          repetido.setDataVencimento(primeiro.getDataVencimento().plusMonths(mes));
        }
      }
      lancamentos.add(repetido);
    }

    return lancamentoFinanceiroRepository.saveAllAndFlush(lancamentos);
  }

  @Transactional
  public void cancelarProximos(UUID id, UUID usuarioId) {
    LancamentoFinanceiro lancamento =
        lancamentoFinanceiroRepository
            .buscarPorIdEUsuarioId(id, usuarioId)
            .orElseThrow(
                () -> new ResourceNotFoundException("Lançamento financeiro não encontrado."));
    if (lancamento.getRepeticaoId() == null) {
      throw new BusinessException("Este lançamento não foi criado com Repetir.");
    }

    int cancelados =
        lancamentoFinanceiroRepository.cancelarPendentesDaRepeticao(
            usuarioId, lancamento.getRepeticaoId(), lancamento.getDataCompetencia());
    if (cancelados == 0) {
      throw new BusinessException("Não há lançamentos a pagar para cancelar nesta repetição.");
    }
  }

  private static LancamentoFinanceiro copiar(LancamentoFinanceiro modelo) {
    return LancamentoFinanceiro.builder()
        .usuario(modelo.getUsuario())
        .conta(modelo.getConta())
        .categoria(modelo.getCategoria())
        .descricao(modelo.getDescricao())
        .tipo(modelo.getTipo())
        .valor(modelo.getValor())
        .dataCompetencia(modelo.getDataCompetencia())
        .dataVencimento(modelo.getDataVencimento())
        .dataCompra(modelo.getDataCompra())
        .status(StatusLancamentoFinanceiro.PENDENTE)
        .observacao(modelo.getObservacao())
        .repeticaoId(modelo.getRepeticaoId())
        .build();
  }

  private static void validarParcelamento(LancamentoFinanceiro compra) {
    if (!compra.getConta().ehCartaoDeCredito()) {
      throw new BusinessException("Só compra no cartão de crédito pode ser parcelada.");
    }
    if (!TipoLancamentoFinanceiro.DESPESA.equals(compra.getTipo())) {
      throw new BusinessException("Só despesa pode ser parcelada.");
    }
    if (compra.getDataPagamento() != null) {
      throw new BusinessException(
          "Compra parcelada fica pendente: cada parcela é paga com a fatura dela.");
    }
  }

  private static void validarRepeticao(long meses) {
    if (meses < 1) {
      throw new BusinessException("Repetir até precisa ser um mês depois do lançamento.");
    }
    if (meses > MAXIMO_DE_MESES_REPETIDOS) {
      throw new BusinessException(
          "Dá para repetir por no máximo %d meses.".formatted(MAXIMO_DE_MESES_REPETIDOS));
    }
  }

  private static String descricaoDaParcela(String descricao, int numero, int parcelas) {
    String sufixo = " (%d/%d)".formatted(numero, parcelas);
    int limite = TAMANHO_DA_DESCRICAO - sufixo.length();
    String base = descricao.length() > limite ? descricao.substring(0, limite).strip() : descricao;
    return base + sufixo;
  }
}
