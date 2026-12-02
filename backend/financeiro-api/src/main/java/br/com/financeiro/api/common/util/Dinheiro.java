package br.com.financeiro.api.common.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class Dinheiro {

  public static final int ESCALA = 2;
  public static final BigDecimal ZERO = BigDecimal.ZERO.setScale(ESCALA);

  private Dinheiro() {}

  public static BigDecimal arredondar(BigDecimal valor) {
    return valor == null ? ZERO : valor.setScale(ESCALA, RoundingMode.HALF_UP);
  }

  public static List<BigDecimal> dividirEmParcelas(BigDecimal total, int parcelas) {
    BigDecimal parcela = total.divide(BigDecimal.valueOf(parcelas), ESCALA, RoundingMode.DOWN);
    BigDecimal primeira = total.subtract(parcela.multiply(BigDecimal.valueOf(parcelas - 1L)));
    List<BigDecimal> valores = new ArrayList<>(Collections.nCopies(parcelas, parcela));
    valores.set(0, primeira.setScale(ESCALA, RoundingMode.HALF_UP));
    return valores;
  }
}
