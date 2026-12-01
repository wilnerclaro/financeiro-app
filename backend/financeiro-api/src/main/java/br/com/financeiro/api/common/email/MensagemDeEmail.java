package br.com.financeiro.api.common.email;

public record MensagemDeEmail(String para, String assunto, String texto, String html) {}
