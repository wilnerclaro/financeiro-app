package br.com.financeiro.api.conta.enums;

public enum TipoConta {
  CONTA_CORRENTE,
  POUPANCA,
  DINHEIRO,
  INVESTIMENTO,
  CARTAO_CREDITO,
  OUTRA;

  public boolean ehBancaria() {
    return this == CONTA_CORRENTE || this == POUPANCA;
  }
}
