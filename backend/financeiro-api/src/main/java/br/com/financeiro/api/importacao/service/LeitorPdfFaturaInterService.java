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
public class LeitorPdfFaturaInterService implements LeitorDeExtratoPdf {
  private static final Pattern MOVIMENTO =
      Pattern.compile(
          "^(\\d{1,2}) de (\\p{L}{3})\\.? (\\d{4})\\s+(.+?)\\s+(\\+\\s?)?"
              + "(R\\$\\s?\\d{1,3}(?:\\.\\d{3})*,\\d{2})$");
  private static final Pattern RODAPE =
      Pattern.compile("^\\d{4}\\*{4}\\d{4}\\s+(" + ConversorDeExtratoService.DATA + ")\\s+R\\$.*$");
  private static final Pattern BENEFICIARIO_VAZIO = Pattern.compile("\\s+-$");
  private static final List<String> MESES =
      List.of("jan", "fev", "mar", "abr", "mai", "jun", "jul", "ago", "set", "out", "nov", "dez");
  private final ConversorDeExtratoService conversor;

  @Override
  public String banco() {
    return "Inter";
  }

  @Override
  public boolean reconhece(List<String> linhas) {
    return conversor.contemLinha(linhas, "Despesas da fatura")
        && linhas.stream()
            .map(NormalizadorTexto::normalizarParaComparacao)
            .anyMatch(linha -> linha.contains("bancointer.com.br") || linha.equals("pontos loop"));
  }

  @Override
  public List<TransacaoLida> ler(List<String> linhas) {
    List<TransacaoLida> transacoes = new ArrayList<>();
    for (String linha : linhas) {
      Matcher movimento = MOVIMENTO.matcher(linha);
      if (movimento.matches()) {
        transacoes.add(transacao(movimento));
      }
    }
    return transacoes;
  }

  @Override
  public LocalDate vencimentoDaFatura(List<String> linhas) {
    return linhas.stream()
        .map(RODAPE::matcher)
        .filter(Matcher::matches)
        .findFirst()
        .map(rodape -> conversor.data(rodape.group(1)))
        .orElseThrow(
            () ->
                new BusinessException(
                    "Não encontramos o vencimento desta fatura. Baixe a fatura de novo pelo app"
                        + " do banco e envie outra vez."));
  }

  private TransacaoLida transacao(Matcher movimento) {
    LocalDate dia = dia(movimento);
    String descricao = BENEFICIARIO_VAZIO.matcher(movimento.group(4)).replaceFirst("");
    BigDecimal valor = conversor.valor(movimento.group(6));
    if (movimento.group(5) == null) {
      return conversor.transacao(dia, descricao, valor.negate());
    }
    TransacaoLida credito = conversor.transacao(dia, descricao, valor);
    return credito.comMotivo(
        NormalizadorTexto.normalizarParaComparacao(descricao).startsWith("pagamento")
            ? "Pagamento da fatura anterior: registre pelo Pagar fatura."
            : "Crédito na fatura: revise e registre manualmente.");
  }

  private LocalDate dia(Matcher movimento) {
    int mes = MESES.indexOf(NormalizadorTexto.normalizarParaComparacao(movimento.group(2))) + 1;
    if (mes == 0) {
      throw new BusinessException("A fatura contém uma data inválida.");
    }
    return conversor.data(
        "%02d/%02d/%s".formatted(Integer.parseInt(movimento.group(1)), mes, movimento.group(3)));
  }
}
