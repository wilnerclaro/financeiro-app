package br.com.financeiro.api.security;

public enum TipoTentativa {
  LOGIN_POR_EMAIL,
  LOGIN_POR_IP,
  CADASTRO_POR_IP,
  GOOGLE_POR_IP,
  RENOVACAO_POR_IP,
  ESQUECI_SENHA_POR_EMAIL,
  ESQUECI_SENHA_POR_IP,
  REDEFINICAO_POR_IP
}
