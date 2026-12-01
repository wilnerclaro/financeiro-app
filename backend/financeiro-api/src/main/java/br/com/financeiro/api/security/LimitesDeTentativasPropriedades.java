package br.com.financeiro.api.security;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.tentativas")
public record LimitesDeTentativasPropriedades(
    Limite loginPorEmail,
    Limite loginPorIp,
    Limite cadastroPorIp,
    Limite googlePorIp,
    Limite renovacaoPorIp) {

  public record Limite(int maximo, Duration janela) {}

  public Limite de(TipoTentativa tipo) {
    return switch (tipo) {
      case LOGIN_POR_EMAIL -> loginPorEmail;
      case LOGIN_POR_IP -> loginPorIp;
      case CADASTRO_POR_IP -> cadastroPorIp;
      case GOOGLE_POR_IP -> googlePorIp;
      case RENOVACAO_POR_IP -> renovacaoPorIp;
    };
  }
}
