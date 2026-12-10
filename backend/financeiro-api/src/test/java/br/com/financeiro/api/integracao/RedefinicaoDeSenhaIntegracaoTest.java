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

@DisplayName("Esqueci minha senha")
class RedefinicaoDeSenhaIntegracaoTest extends IntegracaoTest {

  private static final String NOVA_SENHA = "nova-senha-456";
  private static final String LINK_INVALIDO =
      "Este link para criar uma nova senha é inválido ou já expirou. Peça um novo.";

  @Autowired private JdbcTemplate jdbcTemplate;

  @Test
  @DisplayName(
      "o link do e-mail troca a senha: a nova entra, a antiga deixa de valer e as sessões caem")
  void trocaASenha() throws Exception {
    Sessao usuario = criarUsuario();

    pedirLink(usuario.email().toUpperCase()).andExpect(status().isNoContent());
    MensagemDeEmail email = emailRecebido(usuario.email(), ASSUNTO_NOVA_SENHA);

    assertThat(email.assunto()).isEqualTo("Crie uma nova senha");
    assertThat(email.texto())
        .contains("Olá, Usuário de teste.")
        .contains("http://localhost:4200/redefinir-senha#token=");
    assertThat(email.html()).contains("Usu&aacute;rio de teste").contains("Criar nova senha");

    redefinir(tokenDoLink(email), NOVA_SENHA).andExpect(status().isNoContent());

    entrar(usuario.email(), NOVA_SENHA).andExpect(status().isOk());
    entrar(usuario.email(), SENHA_PADRAO).andExpect(status().isUnauthorized());
    consultar("/api/auth/eu", usuario).andExpect(status().isUnauthorized());
  }

  @Test
  @DisplayName("e-mail sem conta recebe a mesma resposta e nenhum e-mail é enviado")
  void emailSemConta() throws Exception {
    String email = "ninguem-" + UUID.randomUUID() + "@teste.local";

    pedirLink(email).andExpect(status().isNoContent());

    assertThat(emailRecebido(email, ASSUNTO_NOVA_SENHA)).isNull();
  }

  @Test
  @DisplayName("o link só funciona uma vez")
  void usoUnico() throws Exception {
    Sessao usuario = criarUsuario();
    pedirLink(usuario.email());
    String token = tokenDoLink(emailRecebido(usuario.email(), ASSUNTO_NOVA_SENHA));

    redefinir(token, NOVA_SENHA).andExpect(status().isNoContent());

    redefinir(token, "outra-senha-789")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value(LINK_INVALIDO));
  }

  @Test
  @DisplayName("pedir um link novo cancela o anterior")
  void linkNovoCancelaOAnterior() throws Exception {
    Sessao usuario = criarUsuario();
    pedirLink(usuario.email());
    String primeiro = tokenDoLink(emailRecebido(usuario.email(), ASSUNTO_NOVA_SENHA));
    pedirLink(usuario.email());
    String segundo = tokenDoLink(emailRecebido(usuario.email(), ASSUNTO_NOVA_SENHA));

    redefinir(primeiro, NOVA_SENHA).andExpect(status().isBadRequest());
    redefinir(segundo, NOVA_SENHA).andExpect(status().isNoContent());
  }

  @Test
  @DisplayName("link vencido é recusado")
  void linkVencido() throws Exception {
    Sessao usuario = criarUsuario();
    pedirLink(usuario.email());
    jdbcTemplate.update(
        "UPDATE redefinicoes_de_senha SET expira_em = expira_em - INTERVAL '2 hours'"
            + " WHERE usuario_id = ?",
        usuario.id());

    redefinir(tokenDoLink(emailRecebido(usuario.email(), ASSUNTO_NOVA_SENHA)), NOVA_SENHA)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value(LINK_INVALIDO));
  }

  @Test
  @DisplayName("código inventado é recusado")
  void codigoInventado() throws Exception {
    redefinir("codigo-que-nao-existe", NOVA_SENHA)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value(LINK_INVALIDO));
  }

  @Test
  @DisplayName("a nova senha segue as regras do cadastro")
  void senhaForaDasRegras() throws Exception {
    redefinir("qualquer", "somenteletras")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.fieldErrors[0].field").value("senha"));
  }

  @Test
  @DisplayName("trocar a senha libera o login bloqueado por senhas erradas")
  void liberaOLoginBloqueado() throws Exception {
    Sessao usuario = criarUsuario();
    for (int tentativa = 1; tentativa <= 5; tentativa++) {
      entrar(usuario.email(), "senha-errada-123");
    }
    entrar(usuario.email(), SENHA_PADRAO).andExpect(status().isTooManyRequests());

    pedirLink(usuario.email());
    redefinir(tokenDoLink(emailRecebido(usuario.email(), ASSUNTO_NOVA_SENHA)), NOVA_SENHA)
        .andExpect(status().isNoContent());

    entrar(usuario.email(), NOVA_SENHA).andExpect(status().isOk());
  }

  @Test
  @DisplayName("o quarto pedido na mesma hora para o mesmo e-mail recebe 429")
  void limiteDePedidosPorEmail() throws Exception {
    Sessao usuario = criarUsuario();

    for (int pedido = 1; pedido <= 3; pedido++) {
      pedirLink(usuario.email()).andExpect(status().isNoContent());
    }

    pedirLink(usuario.email()).andExpect(status().isTooManyRequests());
  }

  private ResultActions pedirLink(String email) throws Exception {
    return publico(
        "/api/auth/esqueci-senha",
        """
        {"email":"%s"}
        """
            .formatted(email));
  }

  private ResultActions redefinir(String token, String senha) throws Exception {
    return publico(
        "/api/auth/redefinir-senha",
        """
        {"token":"%s","senha":"%s"}
        """
            .formatted(token, senha));
  }

  private ResultActions entrar(String email, String senha) throws Exception {
    return publico(
        "/api/auth/login",
        """
        {"email":"%s","senha":"%s"}
        """
            .formatted(email, senha));
  }

  private ResultActions publico(String url, String corpo) throws Exception {
    return mockMvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(corpo));
  }
}
