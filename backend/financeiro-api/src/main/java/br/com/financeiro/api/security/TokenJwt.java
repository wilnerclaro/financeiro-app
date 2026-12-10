package br.com.financeiro.api.security;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Component;

@Component
public class TokenJwt {

  public static final String CLAIM_TIPO = "tipo";
  public static final String TIPO_ACESSO = "acesso";
  public static final String TIPO_REFRESH = "refresh";
  public static final String CLAIM_EMAIL = "email";
  public static final String CLAIM_SESSAO = "sessao";

  private final JwtPropriedades propriedades;
  private final Clock clock;
  private final VerificadorDeSessao verificadorDeSessao;
  private final JwtEncoder codificador;
  private final JwtDecoder decodificadorDeAcesso;
  private final JwtDecoder decodificadorDeRefresh;

  public TokenJwt(
      JwtPropriedades propriedades, Clock clock, VerificadorDeSessao verificadorDeSessao) {
    this.propriedades = propriedades;
    this.clock = clock;
    this.verificadorDeSessao = verificadorDeSessao;

    SecretKey chave =
        new SecretKeySpec(propriedades.segredo().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    this.codificador = NimbusJwtEncoder.withSecretKey(chave).build();
    this.decodificadorDeAcesso = criarDecodificador(chave, TIPO_ACESSO);
    this.decodificadorDeRefresh = criarDecodificador(chave, TIPO_REFRESH);
  }

  public String gerarTokenDeAcesso(SessaoDoToken sessao, String email) {
    return gerar(sessao, email, TIPO_ACESSO, propriedades.duracaoAcesso().getSeconds());
  }

  public String gerarTokenDeRefresh(SessaoDoToken sessao, String email) {
    return gerar(sessao, email, TIPO_REFRESH, propriedades.duracaoRefresh().getSeconds());
  }

  public SessaoDoToken validarTokenDeRefresh(String token) {
    Jwt jwt = decodificadorDeRefresh.decode(token);
    return new SessaoDoToken(
        UUID.fromString(jwt.getSubject()), UUID.fromString(jwt.getClaimAsString(CLAIM_SESSAO)));
  }

  public JwtDecoder decodificadorDeAcesso() {
    return decodificadorDeAcesso;
  }

  public long duracaoAcessoEmSegundos() {
    return propriedades.duracaoAcesso().getSeconds();
  }

  private String gerar(SessaoDoToken sessao, String email, String tipo, long duracaoEmSegundos) {
    Instant agora = clock.instant();
    JwtClaimsSet claims =
        JwtClaimsSet.builder()
            .issuer(propriedades.emissor())
            .subject(sessao.usuarioId().toString())
            .issuedAt(agora)
            .expiresAt(agora.plusSeconds(duracaoEmSegundos))
            .id(UUID.randomUUID().toString())
            .claim(CLAIM_TIPO, tipo)
            .claim(CLAIM_EMAIL, email)
            .claim(CLAIM_SESSAO, sessao.sessaoId().toString())
            .build();
    JwsHeader cabecalho = JwsHeader.with(MacAlgorithm.HS256).build();
    return codificador.encode(JwtEncoderParameters.from(cabecalho, claims)).getTokenValue();
  }

  private JwtDecoder criarDecodificador(SecretKey chave, String tipoEsperado) {
    NimbusJwtDecoder decodificador =
        NimbusJwtDecoder.withSecretKey(chave).macAlgorithm(MacAlgorithm.HS256).build();

    JwtTimestampValidator validadorDeValidade = new JwtTimestampValidator();
    validadorDeValidade.setClock(clock);

    OAuth2TokenValidator<Jwt> validadorDeTipo =
        jwt ->
            tipoEsperado.equals(jwt.getClaimAsString(CLAIM_TIPO))
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(
                    new OAuth2Error("invalid_token", "Tipo de token inválido.", null));

    OAuth2TokenValidator<Jwt> validadorDeSessao =
        jwt ->
            sessaoAberta(jwt)
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(
                    new OAuth2Error("invalid_token", "Sessão encerrada.", null));

    decodificador.setJwtValidator(
        new DelegatingOAuth2TokenValidator<>(
            validadorDeValidade,
            new JwtIssuerValidator(propriedades.emissor()),
            validadorDeTipo,
            validadorDeSessao));
    return decodificador;
  }

  private boolean sessaoAberta(Jwt jwt) {
    String sessao = jwt.getClaimAsString(CLAIM_SESSAO);
    if (sessao == null || jwt.getSubject() == null) {
      return false;
    }
    try {
      return verificadorDeSessao.estaAberta(
          UUID.fromString(sessao), UUID.fromString(jwt.getSubject()));
    } catch (IllegalArgumentException exception) {
      return false;
    }
  }
}
