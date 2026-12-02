package br.com.financeiro.api.importacao.dto;

import br.com.financeiro.api.importacao.enums.FormatoExtrato;
import java.time.LocalDate;
import java.util.List;

public record ExtratoLido(
    FormatoExtrato formato,
    String banco,
    LocalDate vencimentoDaFatura,
    List<TransacaoLida> transacoes) {

  public ExtratoLido(FormatoExtrato formato, String banco, List<TransacaoLida> transacoes) {
    this(formato, banco, null, transacoes);
  }

  public boolean ehFatura() {
    return vencimentoDaFatura != null;
  }
}
