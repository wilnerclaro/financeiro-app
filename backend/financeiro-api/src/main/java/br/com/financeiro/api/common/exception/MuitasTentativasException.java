package br.com.financeiro.api.common.exception;

import lombok.Getter;

@Getter
public class MuitasTentativasException extends RuntimeException {

  private final long segundosParaTentarDeNovo;

  public MuitasTentativasException(String message, long segundosParaTentarDeNovo) {
    super(message);
    this.segundosParaTentarDeNovo = segundosParaTentarDeNovo;
  }
}
