package br.com.financeiro.api.security;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.tentativas")
public record LimitesDeTentativasPropriedades(
    Limite loginPorEmail,
    Limite loginPorIp,
    Limite cadastroPorIp,
    Limite googlePorIp,
    Limite renovacaoPorIp,
    Limite esqueciSenhaPorEmail,
    Limite esqueciSenhaPorIp,
    Limite redefinicaoPorIp,
    Limite confirmacaoPorIp,
    Limite reenvioDeConfirmacaoPorUsuario) {

  public record Limite(int maximo, Duration janela) {}

  public Limite de(TipoTentativa tipo) {
    return switch (tipo) {
      case LOGIN_POR_EMAIL -> loginPorEmail;
      case LOGIN_POR_IP -> loginPorIp;
      case CADASTRO_POR_IP -> cadastroPorIp;
      case GOOGLE_POR_IP -> googlePorIp;
      case RENOVACAO_POR_IP -> renovacaoPorIp;
      case ESQUECI_SENHA_POR_EMAIL -> esqueciSenhaPorEmail;
      case ESQUECI_SENHA_POR_IP -> esqueciSenhaPorIp;
      case REDEFINICAO_POR_IP -> redefinicaoPorIp;
      case CONFIRMACAO_POR_IP -> confirmacaoPorIp;
      case REENVIO_DE_CONFIRMACAO_POR_USUARIO -> reenvioDeConfirmacaoPorUsuario;
    };
  }
}
