package br.com.financeiro.api.security;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.financeiro.api.common.exception.MuitasTentativasException;
import br.com.financeiro.api.security.LimitesDeTentativasPropriedades.Limite;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Limite de tentativas")
class LimitadorDeTentativasTest {

  private static final String IP = "203.0.113.7";

  private final RelogioAjustavel relogio = new RelogioAjustavel();
  private final LimitadorDeTentativas limitador =
      new LimitadorDeTentativas(
          new LimitesDeTentativasPropriedades(
              new Limite(3, Duration.ofMinutes(15)),
              new Limite(3, Duration.ofMinutes(15)),
              new Limite(2, Duration.ofHours(1)),
              new Limite(3, Duration.ofMinutes(15)),
              new Limite(3, Duration.ofMinutes(15)),
              new Limite(3, Duration.ofHours(1)),
              new Limite(3, Duration.ofHours(1)),
              new Limite(3, Duration.ofMinutes(15)),
              new Limite(3, Duration.ofMinutes(15)),
              new Limite(3, Duration.ofHours(1))),
          relogio);

  @Test
  @DisplayName("bloqueia ao chegar no máximo e diz quanto falta para a janela acabar")
  void bloqueiaNoMaximo() {
    registrarVezes(TipoTentativa.LOGIN_POR_IP, IP, 2);
    assertThatCode(() -> limitador.verificar(TipoTentativa.LOGIN_POR_IP, IP))
        .doesNotThrowAnyException();

    limitador.registrar(TipoTentativa.LOGIN_POR_IP, IP);
    relogio.avancar(Duration.ofMinutes(5));

    assertThatThrownBy(() -> limitador.verificar(TipoTentativa.LOGIN_POR_IP, IP))
        .isInstanceOf(MuitasTentativasException.class)
        .hasMessage("Muitas tentativas seguidas. Tente de novo em 10 minutos.")
        .extracting("segundosParaTentarDeNovo")
        .isEqualTo(600L);
  }

  @Test
  @DisplayName("libera quando a janela termina e recomeça a contagem")
  void liberaQuandoAJanelaTermina() {
    registrarVezes(TipoTentativa.LOGIN_POR_IP, IP, 3);
    relogio.avancar(Duration.ofMinutes(15));

    assertThatCode(() -> limitador.verificar(TipoTentativa.LOGIN_POR_IP, IP))
        .doesNotThrowAnyException();

    registrarVezes(TipoTentativa.LOGIN_POR_IP, IP, 2);
    assertThatCode(() -> limitador.verificar(TipoTentativa.LOGIN_POR_IP, IP))
        .doesNotThrowAnyException();
  }

  @Test
  @DisplayName("no último minuto a mensagem fala em 1 minuto")
  void ultimoMinuto() {
    registrarVezes(TipoTentativa.LOGIN_POR_IP, IP, 3);
    relogio.avancar(Duration.ofMinutes(14).plusSeconds(30));

    assertThatThrownBy(() -> limitador.verificar(TipoTentativa.LOGIN_POR_IP, IP))
        .hasMessage("Muitas tentativas seguidas. Tente de novo em 1 minuto.");
  }

  @Test
  @DisplayName("consumir conta a tentativa e recusa a que passa do máximo")
  void consumir() {
    limitador.consumir(TipoTentativa.CADASTRO_POR_IP, IP);
    limitador.consumir(TipoTentativa.CADASTRO_POR_IP, IP);

    assertThatThrownBy(() -> limitador.consumir(TipoTentativa.CADASTRO_POR_IP, IP))
        .isInstanceOf(MuitasTentativasException.class);
  }

  @Test
  @DisplayName("tipos e identificadores diferentes têm contagens separadas")
  void contagensSeparadas() {
    registrarVezes(TipoTentativa.LOGIN_POR_IP, IP, 3);

    assertThatCode(() -> limitador.verificar(TipoTentativa.RENOVACAO_POR_IP, IP))
        .doesNotThrowAnyException();
    assertThatCode(() -> limitador.verificar(TipoTentativa.LOGIN_POR_IP, "198.51.100.1"))
        .doesNotThrowAnyException();
  }

  @Test
  @DisplayName("limpar zera a contagem")
  void limpar() {
    registrarVezes(TipoTentativa.LOGIN_POR_EMAIL, "fulano@teste.local", 3);

    limitador.limpar(TipoTentativa.LOGIN_POR_EMAIL, "fulano@teste.local");

    assertThatCode(() -> limitador.verificar(TipoTentativa.LOGIN_POR_EMAIL, "fulano@teste.local"))
        .doesNotThrowAnyException();
  }

  @Test
  @DisplayName("ao descartar as janelas vencidas, as contagens abertas continuam valendo")
  void descartaJanelasVencidas() {
    for (int i = 0; i < 10_000; i++) {
      limitador.registrar(TipoTentativa.LOGIN_POR_IP, "10.0." + i);
    }
    relogio.avancar(Duration.ofMinutes(16));

    registrarVezes(TipoTentativa.LOGIN_POR_IP, IP, 3);

    assertThatThrownBy(() -> limitador.verificar(TipoTentativa.LOGIN_POR_IP, IP))
        .isInstanceOf(MuitasTentativasException.class);
    assertThatCode(() -> limitador.verificar(TipoTentativa.LOGIN_POR_IP, "10.0.1"))
        .doesNotThrowAnyException();
  }

  private void registrarVezes(TipoTentativa tipo, String identificador, int vezes) {
    for (int i = 0; i < vezes; i++) {
      limitador.registrar(tipo, identificador);
    }
  }

  private static final class RelogioAjustavel extends Clock {

    private Instant agora = Instant.parse("2026-11-15T12:00:00Z");

    void avancar(Duration duracao) {
      agora = agora.plus(duracao);
    }

    @Override
    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return agora;
    }
  }
}
