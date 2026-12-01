package br.com.financeiro.api.security;

import br.com.financeiro.api.common.exception.MuitasTentativasException;
import br.com.financeiro.api.security.LimitesDeTentativasPropriedades.Limite;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class LimitadorDeTentativas {

  private static final int REGISTROS_ANTES_DE_LIMPAR = 10_000;
  private static final long SEGUNDOS_POR_MINUTO = 60;

  private final LimitesDeTentativasPropriedades limites;
  private final Clock clock;
  private final Map<Chave, Janela> janelas = new ConcurrentHashMap<>();

  public void verificar(TipoTentativa tipo, String identificador) {
    Janela janela = janelas.get(new Chave(tipo, identificador));
    Instant agora = clock.instant();

    if (janela != null
        && janela.estaAberta(agora)
        && janela.tentativas() >= limite(tipo).maximo()) {
      long segundos = Math.max(1, Duration.between(agora, janela.fim()).toSeconds());
      throw new MuitasTentativasException(mensagem(segundos), segundos);
    }
  }

  public void registrar(TipoTentativa tipo, String identificador) {
    removerJanelasVencidasSeCheio();
    Instant agora = clock.instant();
    Limite limite = limite(tipo);

    janelas.compute(
        new Chave(tipo, identificador),
        (chave, janela) ->
            janela == null || !janela.estaAberta(agora)
                ? new Janela(agora.plus(limite.janela()), 1)
                : new Janela(janela.fim(), janela.tentativas() + 1));
  }

  public void consumir(TipoTentativa tipo, String identificador) {
    verificar(tipo, identificador);
    registrar(tipo, identificador);
  }

  public void limpar(TipoTentativa tipo, String identificador) {
    janelas.remove(new Chave(tipo, identificador));
  }

  private Limite limite(TipoTentativa tipo) {
    return limites.de(tipo);
  }

  private void removerJanelasVencidasSeCheio() {
    if (janelas.size() >= REGISTROS_ANTES_DE_LIMPAR) {
      Instant agora = clock.instant();
      janelas.values().removeIf(janela -> !janela.estaAberta(agora));
    }
  }

  private static String mensagem(long segundos) {
    long minutos = Math.ceilDiv(segundos, SEGUNDOS_POR_MINUTO);
    String espera = minutos == 1 ? "1 minuto" : minutos + " minutos";
    return "Muitas tentativas seguidas. Tente de novo em %s.".formatted(espera);
  }

  private record Chave(TipoTentativa tipo, String identificador) {}

  private record Janela(Instant fim, int tentativas) {

    boolean estaAberta(Instant agora) {
      return agora.isBefore(fim);
    }
  }
}
