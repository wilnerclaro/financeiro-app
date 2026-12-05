package br.com.financeiro.api.importacao.service;

import br.com.financeiro.api.common.exception.BusinessException;
import br.com.financeiro.api.common.util.NormalizadorTexto;
import br.com.financeiro.api.importacao.dto.TransacaoLida;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class LeitorPdfFaturaNubankService implements LeitorDeExtratoPdf {
  private static final String DIA = "(\\d{2}) (\\p{L}{3})";
  private static final Pattern MOVIMENTO =
      Pattern.compile(
          "^" + DIA + "\\s+(.+?)\\s+([-−]?R\\$\\s?\\d{1,3}(?:\\.\\d{3})*,\\d{2})$",
          Pattern.UNICODE_CHARACTER_CLASS);
  private static final Pattern VENCIMENTO =
      Pattern.compile("data de vencimento: " + DIA + " (\\d{4})");
  private static final Pattern EMISSAO = Pattern.compile("emissao e envio " + DIA + " (\\d{4})");
  private static final Pattern CARTAO = Pattern.compile("^[•*]+\\s*\\d{4}\\s+");
  private static final Pattern PARCELA =
      Pattern.compile("\\s+-\\s+Parcela (\\d{1,2})/(\\d{1,2})$", Pattern.CASE_INSENSITIVE);
  private static final String TRANSACOES = "transacoes de ";
  private static final List<String> MESES =
      List.of("jan", "fev", "mar", "abr", "mai", "jun", "jul", "ago", "set", "out", "nov", "dez");
  private final ConversorDeExtratoService conversor;

  @Override
  public String banco() {
    return "Nubank";
  }

  @Override
  public boolean reconhece(List<String> linhas) {
    List<String> normalizadas =
        linhas.stream().map(NormalizadorTexto::normalizarParaComparacao).toList();
    return normalizadas.stream().anyMatch(linha -> linha.startsWith(TRANSACOES))
        && normalizadas.stream()
            .anyMatch(linha -> linha.contains("nu pagamentos") || linha.contains("nubank"));
  }

  @Override
  public List<TransacaoLida> ler(List<String> linhas) {
    LocalDate fechamento = procurar(linhas, EMISSAO).orElseGet(() -> vencimentoDaFatura(linhas));
    List<TransacaoLida> transacoes = new ArrayList<>();
    boolean nasTransacoes = false;
    for (String linha : linhas) {
      if (NormalizadorTexto.normalizarParaComparacao(linha).startsWith(TRANSACOES)) {
        nasTransacoes = true;
        continue;
      }
      Matcher movimento = MOVIMENTO.matcher(linha);
      if (nasTransacoes && movimento.matches()) {
        transacoes.add(transacao(movimento, fechamento));
      }
    }
    return transacoes;
  }

  @Override
  public LocalDate vencimentoDaFatura(List<String> linhas) {
    return procurar(linhas, VENCIMENTO)
        .orElseThrow(
            () ->
                new BusinessException(
                    "Não encontramos o vencimento desta fatura. Baixe a fatura de novo pelo app"
                        + " do banco e envie outra vez."));
  }

  private Optional<LocalDate> procurar(List<String> linhas, Pattern padrao) {
    return linhas.stream()
        .map(linha -> padrao.matcher(NormalizadorTexto.normalizarParaComparacao(linha)))
        .filter(Matcher::find)
        .findFirst()
        .map(data -> data(data.group(1), data.group(2), Integer.parseInt(data.group(3))));
  }

  private TransacaoLida transacao(Matcher movimento, LocalDate fechamento) {
    int mes = mes(movimento.group(2));
    int diaDoMes = Integer.parseInt(movimento.group(1));
    boolean depoisDoFechamento =
        mes > fechamento.getMonthValue()
            || mes == fechamento.getMonthValue() && diaDoMes > fechamento.getDayOfMonth();
    LocalDate dia =
        data(
            movimento.group(1),
            movimento.group(2),
            fechamento.getYear() - (depoisDoFechamento ? 1 : 0));
    String descricao = CARTAO.matcher(movimento.group(3)).replaceFirst("");
    Matcher parcela = PARCELA.matcher(descricao);
    if (parcela.find()) {
      descricao =
          descricao.substring(0, parcela.start())
              + " (Parcela %02d de %02d)"
                  .formatted(
                      Integer.parseInt(parcela.group(1)), Integer.parseInt(parcela.group(2)));
    }
    BigDecimal valor = conversor.valor(movimento.group(4).replace('−', '-'));
    TransacaoLida transacao = conversor.transacao(dia, descricao, valor.negate());
    if (valor.signum() >= 0) {
      return transacao;
    }
    return transacao.comMotivo(
        NormalizadorTexto.normalizarParaComparacao(descricao).startsWith("pagamento")
            ? "Pagamento da fatura anterior: registre pelo Pagar fatura."
            : "Crédito na fatura: revise e registre manualmente.");
  }

  private LocalDate data(String dia, String mes, int ano) {
    return conversor.data("%s/%02d/%d".formatted(dia, mes(mes), ano));
  }

  private int mes(String abreviacao) {
    int numero = MESES.indexOf(NormalizadorTexto.normalizarParaComparacao(abreviacao)) + 1;
    if (numero == 0) {
      throw new BusinessException("A fatura contém uma data inválida.");
    }
    return numero;
  }
}
