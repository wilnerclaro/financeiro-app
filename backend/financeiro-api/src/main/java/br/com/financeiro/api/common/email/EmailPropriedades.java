package br.com.financeiro.api.common.email;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.email")
public record EmailPropriedades(String remetente, String urlDoApp, String servidor) {

  public boolean envioLigado() {
    return servidor != null && !servidor.isBlank();
  }
}
