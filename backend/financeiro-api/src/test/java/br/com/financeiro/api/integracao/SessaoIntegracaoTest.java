package br.com.financeiro.api.integracao;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.web.servlet.ResultActions;

@DisplayName("Sessões")
class SessaoIntegracaoTest extends IntegracaoTest {

  private static final String SEGREDO = "segredo-apenas-para-testes-com-mais-de-32-bytes";

  @Autowired private Clock clock;

  @Test
  @DisplayName("sair encerra a sessão: o token de acesso e o refresh dela deixam de valer")
  void sairEncerraASessao() throws Exception {
    Sessao sessao = criarUsuario();

    sair(sessao).andExpect(status().isNoContent());

    consultar("/api/auth/eu", sessao).andExpect(status().isUnauthorized());
    renovar(sessao.refreshToken())
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.message").value("Refresh token inválido ou expirado."));
  }

  @Test
  @DisplayName("sair de novo, ou com um refresh inválido, responde 204 sem mexer em nada")
  void sairEhIdempotente() throws Exception {
    Sessao sessao = criarUsuario();
    Sessao outra = entrar(sessao.email());

    sair(sessao).andExpect(status().isNoContent());
    sair(sessao).andExpect(status().isNoContent());
    sairCom(sessao.accessToken()).andExpect(status().isNoContent());
    sairCom("token-qualquer").andExpect(status().isNoContent());

    consultar("/api/auth/eu", outra).andExpect(status().isOk());
  }

  @Test
  @DisplayName("sair num aparelho não derruba a sessão aberta em outro")
  void sairNaoDerrubaOutrosAparelhos() throws Exception {
    Sessao celular = criarUsuario();
    Sessao computador = entrar(celular.email());

    sair(celular).andExpect(status().isNoContent());

    consultar("/api/auth/eu", computador).andExpect(status().isOk());
    renovar(computador.refreshToken()).andExpect(status().isOk());
  }

  @Test
  @DisplayName("o refresh renovado continua na mesma sessão e cai junto quando ela é encerrada")
  void refreshFicaNaMesmaSessao() throws Exception {
    Sessao sessao = criarUsuario();
    Sessao renovada =
        sessaoDe(
            renovar(sessao.refreshToken())
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString());

    sair(renovada).andExpect(status().isNoContent());

    consultar("/api/auth/eu", sessao).andExpect(status().isUnauthorized());
    renovar(renovada.refreshToken()).andExpect(status().isUnauthorized());
  }

  @Test
  @DisplayName("sair sem o refresh token responde 400")
  void sairSemRefresh() throws Exception {
    mockMvc
        .perform(post("/api/auth/sair").contentType(MediaType.APPLICATION_JSON).content("{}"))
        .andExpect(status().isBadRequest());
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "nao-e-uuid"})
  @DisplayName("token sem sessão válida, como os emitidos antes das sessões, não entra")
  void tokenSemSessao(String sessao) throws Exception {
    Sessao usuario = criarUsuario();
    String token = tokenDeAcessoCom(usuario.id(), sessao);

    mockMvc
        .perform(get("/api/auth/eu").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isUnauthorized());
  }

  @Test
  @DisplayName("o token de uma sessão não serve para outro usuário")
  void sessaoDeOutroUsuario() throws Exception {
    Sessao dona = criarUsuario();
    Sessao outro = criarUsuario();
    String sessaoDaDona = sessaoDoToken(dona.accessToken());

    String token = tokenDeAcessoCom(outro.id(), sessaoDaDona);

    mockMvc
        .perform(get("/api/auth/eu").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isUnauthorized());
  }

  private ResultActions sair(Sessao sessao) throws Exception {
    return sairCom(sessao.refreshToken());
  }

  private ResultActions sairCom(String refreshToken) throws Exception {
    return comRefresh("/api/auth/sair", refreshToken);
  }

  private ResultActions renovar(String refreshToken) throws Exception {
    return comRefresh("/api/auth/refresh", refreshToken);
  }

  private ResultActions comRefresh(String url, String refreshToken) throws Exception {
    return mockMvc.perform(
        post(url)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"refreshToken\":\"%s\"}".formatted(refreshToken)));
  }

  private Sessao entrar(String email) throws Exception {
    String json =
        mockMvc
            .perform(
                post("/api/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"email\":\"%s\",\"senha\":\"%s\"}".formatted(email, SENHA_PADRAO)))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return sessaoDe(json);
  }

  private static String sessaoDoToken(String token) {
    String carga =
        new String(Base64.getUrlDecoder().decode(token.split("\\.")[1]), StandardCharsets.UTF_8);
    return JsonPath.read(carga, "$.sessao");
  }

  private String tokenDeAcessoCom(UUID usuarioId, String sessao) {
    Instant agora = clock.instant();
    JwtClaimsSet.Builder claims =
        JwtClaimsSet.builder()
            .issuer("financeiro-api")
            .subject(usuarioId.toString())
            .issuedAt(agora)
            .expiresAt(agora.plusSeconds(600))
            .claim("tipo", "acesso");
    if (!sessao.isEmpty()) {
      claims.claim("sessao", sessao);
    }
    NimbusJwtEncoder codificador =
        NimbusJwtEncoder.withSecretKey(
                new SecretKeySpec(SEGREDO.getBytes(StandardCharsets.UTF_8), "HmacSHA256"))
            .build();
    return codificador
        .encode(
            JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims.build()))
        .getTokenValue();
  }
}
