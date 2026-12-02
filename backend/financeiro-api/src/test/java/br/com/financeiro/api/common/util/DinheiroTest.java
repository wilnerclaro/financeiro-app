package br.com.financeiro.api.common.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Dinheiro (escala monetária de 2 casas)")
class DinheiroTest {

  @Test
  @DisplayName("arredonda para 2 casas com HALF_UP e trata nulo como zero")
  void arredonda() {
    assertThat(Dinheiro.arredondar(new BigDecimal("10.005"))).isEqualTo(new BigDecimal("10.01"));
    assertThat(Dinheiro.arredondar(new BigDecimal("7"))).isEqualTo(new BigDecimal("7.00"));
    assertThat(Dinheiro.arredondar(null)).isEqualTo(new BigDecimal("0.00"));
  }

  @Test
  @DisplayName("divide em parcelas e deixa os centavos que sobram na primeira")
  void divideEmParcelas() {
    assertThat(Dinheiro.dividirEmParcelas(new BigDecimal("100.00"), 3))
        .containsExactly(new BigDecimal("33.34"), new BigDecimal("33.33"), new BigDecimal("33.33"));
    assertThat(Dinheiro.dividirEmParcelas(new BigDecimal("50"), 2))
        .containsExactly(new BigDecimal("25.00"), new BigDecimal("25.00"));
    assertThat(Dinheiro.dividirEmParcelas(new BigDecimal("0.05"), 3))
        .containsExactly(new BigDecimal("0.03"), new BigDecimal("0.01"), new BigDecimal("0.01"));
    assertThat(Dinheiro.dividirEmParcelas(new BigDecimal("10.00"), 1))
        .isEqualTo(List.of(new BigDecimal("10.00")));
  }
}
