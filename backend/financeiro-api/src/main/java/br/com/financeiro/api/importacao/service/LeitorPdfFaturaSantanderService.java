package br.com.financeiro.api.importacao.service;

import br.com.financeiro.api.common.exception.BusinessException;
import br.com.financeiro.api.common.util.NormalizadorTexto;
import br.com.financeiro.api.importacao.dto.TransacaoLida;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class LeitorPdfFaturaSantanderService implements LeitorDeExtratoPdf {
  private static final String VALOR = "-?\\d{1,3}(?:\\.\\d{3})*,\\d{2}";
  private static final Pattern MOVIMENTO =
      Pattern.compile(
          "^(?:\\d\\s+)?(\\d{2})/(\\d{2})\\s+(.+?)(?:\\s+(\\d{2})/(\\d{2}))?\\s+("
              + VALOR
              + ")(?:\\s+"
              + VALOR
              + ")?$");
  private static final Pattern FECHAMENTO = Pattern.compile("realizados ate (\\d{2})/(\\d{2})");
  private static final Pattern DATA = Pattern.compile("^" + ConversorDeExtratoService.DATA + "$");
  private static final String INICIO = "detalhamento da fatura";
  private static final String FIM = "resumo da fatura";
  private static final int PARCELAS_EM_UM_ANO = 12;
  private final ConversorDeExtratoService conversor;

  @Override
  public String banco() {
    return "Santander";
  }

  @Override
  public boolean leNaOrdemDoArquivo() {
    return true;
  }

  @Override
  public boolean reconhece(List<String> linhas) {
    return conversor.contemLinha(linhas, INICIO)
        && linhas.stream()
            .map(NormalizadorTexto::normalizarParaComparacao)
            .anyMatch(linha -> linha.contains("santander"));
  }

  @Override
  public List<TransacaoLida> ler(List<String> linhas) {
    LocalDate fechamento = fechamento(linhas);
    List<TransacaoLida> transacoes = new ArrayList<>();
    boolean noDetalhamento = false;
    for (String linha : linhas) {
      String normalizada = NormalizadorTexto.normalizarParaComparacao(linha);
      if (INICIO.equals(normalizada)) {
        noDetalhamento = true;
      } else if (FIM.equals(normalizada)) {
        noDetalhamento = false;
      } else if (noDetalhamento) {
        Matcher movimento = MOVIMENTO.matcher(linha);
        if (movimento.matches()) {
          transacoes.add(transacao(movimento, fechamento));
        }
      }
    }
    return transacoes;
  }

  @Override
  public LocalDate vencimentoDaFatura(List<String> linhas) {
    for (int i = 0; i < linhas.size() - 1; i++) {
      if ("vencimento".equals(NormalizadorTexto.normalizarParaComparacao(linhas.get(i)))
          && DATA.matcher(linhas.get(i + 1)).matches()) {
        return conversor.data(linhas.get(i + 1));
      }
    }
    throw new BusinessException(
        "Não encontramos o vencimento desta fatura. Baixe a fatura de novo pelo app do banco e"
            + " envie outra vez.");
  }

  private LocalDate fechamento(List<String> linhas) {
    LocalDate vencimento = vencimentoDaFatura(linhas);
    return linhas.stream()
        .map(linha -> FECHAMENTO.matcher(NormalizadorTexto.normalizarParaComparacao(linha)))
        .filter(Matcher::find)
        .findFirst()
        .map(dia -> ateOLimite(dia.group(1), dia.group(2), vencimento))
        .orElse(vencimento);
  }

  private TransacaoLida transacao(Matcher movimento, LocalDate fechamento) {
    String descricao = movimento.group(3);
    LocalDate limite = fechamento;
    if (movimento.group(4) != null) {
      int parcela = Integer.parseInt(movimento.group(4));
      descricao += " (Parcela %s de %s)".formatted(movimento.group(4), movimento.group(5));
      if (parcela > PARCELAS_EM_UM_ANO) {
        limite = fechamento.minusMonths(parcela - 1L);
      }
    }
    LocalDate dia = ateOLimite(movimento.group(1), movimento.group(2), limite);
    BigDecimal valor = conversor.valor(movimento.group(6));
    TransacaoLida transacao = conversor.transacao(dia, descricao, valor.negate());
    if (valor.signum() >= 0) {
      return transacao;
    }
    return transacao.comMotivo(
        NormalizadorTexto.normalizarParaComparacao(descricao).startsWith("pagamento")
            ? "Pagamento da fatura anterior: registre pelo Pagar fatura."
            : "Crédito na fatura: revise e registre manualmente.");
  }

  private LocalDate ateOLimite(String dia, String mes, LocalDate limite) {
    int diaDoMes = Integer.parseInt(dia);
    int mesDoAno = Integer.parseInt(mes);
    boolean depoisDoLimite =
        mesDoAno > limite.getMonthValue()
            || mesDoAno == limite.getMonthValue() && diaDoMes > limite.getDayOfMonth();
    int ano = depoisDoLimite ? limite.getYear() - 1 : limite.getYear();
    return conversor.data("%s/%s/%d".formatted(dia, mes, ano));
  }
}
