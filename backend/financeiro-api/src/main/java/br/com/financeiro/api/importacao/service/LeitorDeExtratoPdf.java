package br.com.financeiro.api.importacao.service;

import br.com.financeiro.api.importacao.dto.TransacaoLida;
import java.time.LocalDate;
import java.util.List;

public interface LeitorDeExtratoPdf {
  String banco();

  default boolean leNaOrdemDoArquivo() {
    return false;
  }

  boolean reconhece(List<String> linhas);

  List<TransacaoLida> ler(List<String> linhas);

  default LocalDate vencimentoDaFatura(List<String> linhas) {
    return null;
  }
}
