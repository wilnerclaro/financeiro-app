package br.com.financeiro.api.common.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

public final class TokenAleatorio {

  private static final int BYTES_DO_TOKEN = 32;
  private static final SecureRandom GERADOR = new SecureRandom();

  private TokenAleatorio() {}

  public static String gerar() {
    byte[] bytes = new byte[BYTES_DO_TOKEN];
    GERADOR.nextBytes(bytes);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  public static String resumir(String token) {
    try {
      byte[] resumo =
          MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(resumo);
    } catch (NoSuchAlgorithmException exception) {
      throw new IllegalStateException("SHA-256 indisponível na JVM.", exception);
    }
  }
}
