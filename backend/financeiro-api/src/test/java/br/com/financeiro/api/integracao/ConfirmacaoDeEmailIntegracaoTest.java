package br.com.financeiro.api.integracao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.financeiro.api.common.email.MensagemDeEmail;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

@DisplayName("Confirmação de e-mail")
class ConfirmacaoDeEmailIntegracaoTest extends IntegracaoTest {

  private static final String LINK_INVALIDO =
      "Este link de confirmação é inválido ou já expirou. Peça um novo dentro do app.";

  @Autowired private JdbcTemplate jdbcTemplate;

  @Test
  @DisplayName("o cadastro manda o link e a conta fica confirmada depois de abri-lo")
  void confirmaPeloLinkDoCadastro() throws Exception {
    String email = UUID.randomUUID() + "@teste.local";
    String json =
        mockMvc
            .perform(
                post("/api/auth/cadastro")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {"nome":"Bia","email":"%s","senha":"%s"}
                        """
                            .formatted(email, SENHA_PADRAO)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.usuario.emailConfirmado").value(false))
            .andReturn()
            .getResponse()
            .getContentAsString();
    Sessao usuario = sessaoDe(json);

    MensagemDeEmail recebido = emailRecebido(email, ASSUNTO_CONFIRMACAO);
    assertThat(recebido.texto())
        .contains("Olá, Bia.")
        .contains("http://localhost:4200/confirmar-email#token=");
    assertThat(recebido.html()).contains("Confirmar e-mail");

    confirmarEmail(tokenDoLink(recebido)).andExpect(status().isNoContent());

    consultar("/api/auth/eu", usuario).andExpect(jsonPath("$.emailConfirmado").value(true));
  }

  @Test
  @DisplayName("o link de confirmação só funciona uma vez")
  void usoUnico() throws Exception {
    Sessao usuario = criarUsuario();
    String token = tokenDoLink(emailRecebido(usuario.email(), ASSUNTO_CONFIRMACAO));

    confirmarEmail(token).andExpect(status().isNoContent());

    confirmarEmail(token)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value(LINK_INVALIDO));
  }

  @Test
  @DisplayName("link vencido é recusado e a conta continua sem confirmar")
  void linkVencido() throws Exception {
    Sessao usuario = criarUsuario();
    jdbcTemplate.update(
        "UPDATE confirmacoes_de_email SET expira_em = expira_em - INTERVAL '2 days'"
            + " WHERE usuario_id = ?",
        usuario.id());

    confirmarEmail(tokenDoLink(emailRecebido(usuario.email(), ASSUNTO_CONFIRMACAO)))
        .andExpect(status().isBadRequest());

    consultar("/api/auth/eu", usuario).andExpect(jsonPath("$.emailConfirmado").value(false));
  }

  @Test
  @DisplayName("reenviar manda um link novo e cancela o anterior")
  void reenviar() throws Exception {
    Sessao usuario = criarUsuario();
    String primeiro = tokenDoLink(emailRecebido(usuario.email(), ASSUNTO_CONFIRMACAO));

    reenviar(usuario).andExpect(status().isNoContent());
    String segundo = tokenDoLink(emailRecebido(usuario.email(), ASSUNTO_CONFIRMACAO));

    assertThat(segundo).isNotEqualTo(primeiro);
    confirmarEmail(primeiro).andExpect(status().isBadRequest());
    confirmarEmail(segundo).andExpect(status().isNoContent());
  }

  @Test
  @DisplayName("com o e-mail já confirmado, reenviar não manda nada")
  void reenviarJaConfirmado() throws Exception {
    Sessao usuario = criarUsuario();
    confirmarEmail(tokenDoLink(emailRecebido(usuario.email(), ASSUNTO_CONFIRMACAO)));
    MensagemDeEmail antes = emailRecebido(usuario.email(), ASSUNTO_CONFIRMACAO);

    reenviar(usuario).andExpect(status().isNoContent());

    assertThat(emailRecebido(usuario.email(), ASSUNTO_CONFIRMACAO)).isSameAs(antes);
  }

  @Test
  @DisplayName("o quarto reenvio na mesma hora recebe 429")
  void limiteDeReenvios() throws Exception {
    Sessao usuario = criarUsuario();

    for (int pedido = 1; pedido <= 3; pedido++) {
      reenviar(usuario).andExpect(status().isNoContent());
    }

    reenviar(usuario).andExpect(status().isTooManyRequests());
  }

  @Test
  @DisplayName("reenviar exige estar logado")
  void reenviarSemToken() throws Exception {
    mockMvc.perform(post("/api/auth/reenviar-confirmacao")).andExpect(status().isUnauthorized());
  }

  @Test
  @DisplayName("criar uma nova senha pelo e-mail também confirma o e-mail")
  void novaSenhaConfirma() throws Exception {
    Sessao usuario = criarUsuario();
    mockMvc.perform(
        post("/api/auth/esqueci-senha")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"email\":\"%s\"}".formatted(usuario.email())));
    String token = tokenDoLink(emailRecebido(usuario.email(), ASSUNTO_NOVA_SENHA));

    mockMvc
        .perform(
            post("/api/auth/redefinir-senha")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"%s\",\"senha\":\"nova-senha-456\"}".formatted(token)))
        .andExpect(status().isNoContent());

    mockMvc
        .perform(
            post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"email\":\"%s\",\"senha\":\"nova-senha-456\"}".formatted(usuario.email())))
        .andExpect(jsonPath("$.usuario.emailConfirmado").value(true));
  }

  private ResultActions reenviar(Sessao usuario) throws Exception {
    return postar(usuario, "/api/auth/reenviar-confirmacao", "");
  }
}
