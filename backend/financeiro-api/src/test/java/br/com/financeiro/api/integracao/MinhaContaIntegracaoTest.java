package br.com.financeiro.api.integracao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.financeiro.api.security.IdentidadeGoogle;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

@DisplayName("Minha conta: baixar dados e excluir conta")
class MinhaContaIntegracaoTest extends IntegracaoTest {

  private static final String URL = "/api/minha-conta";

  @Autowired private JdbcTemplate jdbcTemplate;

  @Test
  @DisplayName("baixar meus dados traz tudo o que o usuário cadastrou, num arquivo JSON")
  void baixarDados() throws Exception {
    Sessao usuario = criarUsuario();
    UUID[] ids = cadastrarDeTudo(usuario);

    consultar(URL + "/dados", usuario)
        .andExpect(status().isOk())
        .andExpect(
            header()
                .string(
                    "Content-Disposition",
                    "attachment; filename=\"meus-dados-financeiro-2026-06-15.json\""))
        .andExpect(jsonPath("$.usuario.email").value(usuario.email()))
        .andExpect(jsonPath("$.usuario.nome").value("Usuário de teste"))
        .andExpect(jsonPath("$.usuario.entraCom", hasSize(0)))
        .andExpect(jsonPath("$.contas", hasSize(2)))
        .andExpect(jsonPath("$.contas[?(@.nome == 'Nubank da Ana')].saldoInicial").value(1000.0))
        .andExpect(jsonPath("$.categorias[?(@.nome == 'Supermercado')].tipo").value("DESPESA"))
        .andExpect(jsonPath("$.lancamentos", hasSize(1)))
        .andExpect(jsonPath("$.lancamentos[0].descricao").value("Lançamento de teste"))
        .andExpect(jsonPath("$.lancamentos[0].contaId").value(ids[0].toString()))
        .andExpect(jsonPath("$.transferencias[0].descricao").value("Reserva"))
        .andExpect(jsonPath("$.orcamento[0].valorPrevisto").value(800.0))
        .andExpect(jsonPath("$.metas[0].nome").value("Viagem para Gramado"))
        .andExpect(jsonPath("$.movimentosDasMetas[0].metaId").value(ids[2].toString()))
        .andExpect(jsonPath("$.movimentosDasMetas[0].aporte").value(300.0));
  }

  @Test
  @DisplayName("os dados baixados são só do usuário logado")
  void baixarDadosIsolado() throws Exception {
    Sessao dono = criarUsuario();
    cadastrarDeTudo(dono);
    Sessao outro = criarUsuario();

    consultar(URL + "/dados", outro)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.usuario.email").value(outro.email()))
        .andExpect(jsonPath("$.contas", hasSize(0)))
        .andExpect(jsonPath("$.lancamentos", hasSize(0)))
        .andExpect(jsonPath("$.transferencias", hasSize(0)))
        .andExpect(jsonPath("$.orcamento", hasSize(0)))
        .andExpect(jsonPath("$.metas", hasSize(0)));
  }

  @Test
  @DisplayName("excluir pede o e-mail da conta; um e-mail diferente não apaga nada")
  void excluirComEmailErrado() throws Exception {
    Sessao usuario = criarUsuario();

    excluir(usuario, "outra-pessoa@teste.local")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("O e-mail digitado não é o desta conta."));
    excluir(usuario, "").andExpect(status().isBadRequest());

    consultar("/api/auth/eu", usuario).andExpect(status().isOk());
  }

  @Test
  @DisplayName("excluir apaga os dados pessoais e os textos, encerra as sessões e libera o e-mail")
  void excluir() throws Exception {
    Sessao usuario = criarUsuario();
    UUID[] ids = cadastrarDeTudo(usuario);
    Sessao outroAparelho = entrar(usuario.email());

    excluir(usuario, usuario.email().toUpperCase()).andExpect(status().isNoContent());

    consultar("/api/auth/eu", usuario).andExpect(status().isUnauthorized());
    consultar("/api/auth/eu", outroAparelho).andExpect(status().isUnauthorized());
    login(usuario.email()).andExpect(status().isUnauthorized());

    Map<String, Object> linha =
        jdbcTemplate.queryForMap(
            "SELECT nome, email, senha_hash, ativo, excluido_em FROM usuarios WHERE id = ?",
            usuario.id());
    assertThat(linha.get("nome")).isEqualTo("Conta excluída");
    assertThat((String) linha.get("email")).doesNotContain(usuario.email());
    assertThat(linha.get("senha_hash")).isNull();
    assertThat(linha.get("ativo")).isEqualTo(false);
    assertThat(linha.get("excluido_em")).isNotNull();

    assertThat(textos("SELECT nome FROM contas WHERE usuario_id = ?", usuario.id()))
        .hasSize(2)
        .allMatch(nome -> nome.startsWith("Conta "))
        .noneMatch(nome -> nome.contains("Nubank"));
    assertThat(textos("SELECT nome FROM categorias WHERE usuario_id = ?", usuario.id()))
        .allMatch(nome -> nome.startsWith("Categoria "));
    assertThat(textos("SELECT nome FROM metas WHERE usuario_id = ?", usuario.id()))
        .containsExactly("Meta " + ids[2]);
    assertThat(
            textos(
                "SELECT descricao || coalesce(observacao, '') FROM lancamentos_financeiros"
                    + " WHERE usuario_id = ?",
                usuario.id()))
        .containsExactly("Lançamento");
    assertThat(textos("SELECT descricao FROM transferencias WHERE usuario_id = ?", usuario.id()))
        .containsOnlyNulls();
    assertThat(
            jdbcTemplate.queryForObject(
                "SELECT count(*) FROM orcamentos_mensais WHERE usuario_id = ?",
                Long.class,
                usuario.id()))
        .isEqualTo(1L);

    cadastrar(usuario.email());
  }

  @Test
  @DisplayName("excluir desliga o Google: o mesmo login do Google depois cria uma conta nova")
  void excluirDesligaOGoogle() throws Exception {
    String email = UUID.randomUUID() + "@gmail.com";
    String token = UUID.randomUUID().toString();
    TOKENS_GOOGLE.put(token, new IdentidadeGoogle(UUID.randomUUID().toString(), email, "Bia"));
    Sessao peloGoogle = sessaoDe(entrarComGoogle(token));
    consultar(URL + "/dados", peloGoogle)
        .andExpect(jsonPath("$.usuario.entraCom[0]").value("GOOGLE"));

    excluir(peloGoogle, email).andExpect(status().isNoContent());

    Sessao novaConta = sessaoDe(entrarComGoogle(token));
    assertThat(novaConta.id()).isNotEqualTo(peloGoogle.id());
    assertThat(
            textos("SELECT sujeito FROM usuario_identidades WHERE usuario_id = ?", peloGoogle.id()))
        .allMatch(sujeito -> sujeito.startsWith("excluida-"));
  }

  @Test
  @DisplayName("excluir não mexe nos dados de outro usuário")
  void excluirIsolado() throws Exception {
    Sessao quemFica = criarUsuario();
    cadastrarDeTudo(quemFica);
    Sessao quemSai = criarUsuario();

    excluir(quemSai, quemSai.email()).andExpect(status().isNoContent());

    consultar(URL + "/dados", quemFica)
        .andExpect(jsonPath("$.contas[?(@.nome == 'Nubank da Ana')]", hasSize(1)))
        .andExpect(jsonPath("$.lancamentos[0].descricao").value("Lançamento de teste"))
        .andExpect(jsonPath("$.metas[0].nome").value("Viagem para Gramado"));
  }

  private UUID[] cadastrarDeTudo(Sessao usuario) throws Exception {
    UUID nubank = criarConta(usuario, "Nubank da Ana", "1000.00");
    UUID reserva = criarConta(usuario, "Reserva", "0.00");
    UUID supermercado = categoriaPadrao(usuario, "Supermercado");
    criarLancamento(usuario, nubank, supermercado, "DESPESA", "150.00", HOJE, HOJE)
        .andExpect(status().isCreated());
    postar(
            usuario,
            "/api/transferencias",
            """
            {"contaOrigemId":"%s","contaDestinoId":"%s","valor":100.00,
             "dataTransferencia":"%s","descricao":"Reserva"}
            """
                .formatted(nubank, reserva, HOJE))
        .andExpect(status().isCreated());
    atualizar(
            usuario,
            "/api/orcamentos/2026/6",
            "{\"itens\":[{\"categoriaId\":\"%s\",\"valorPrevisto\":800.00}]}"
                .formatted(supermercado))
        .andExpect(status().isOk());
    UUID meta =
        idDe(
            postar(
                    usuario,
                    "/api/metas",
                    """
                    {"nome":"Viagem para Gramado","valorNecessario":5000.00,
                     "investimentoInicial":0}
                    """)
                .andExpect(status().isCreated()));
    atualizar(usuario, "/api/metas/" + meta + "/movimentos/2026/6", "{\"aporte\":300,\"juros\":0}")
        .andExpect(status().isOk());
    return new UUID[] {nubank, reserva, meta};
  }

  private List<String> textos(String sql, UUID usuarioId) {
    return jdbcTemplate.queryForList(sql, String.class, usuarioId);
  }

  private ResultActions excluir(Sessao usuario, String email) throws Exception {
    return mockMvc.perform(
        autenticado(delete(URL), usuario)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"email\":\"%s\"}".formatted(email)));
  }

  private ResultActions login(String email) throws Exception {
    return mockMvc.perform(
        post("/api/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"email\":\"%s\",\"senha\":\"%s\"}".formatted(email, SENHA_PADRAO)));
  }

  private Sessao entrar(String email) throws Exception {
    return sessaoDe(
        login(email).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
  }

  private String entrarComGoogle(String token) throws Exception {
    return mockMvc
        .perform(
            post("/api/auth/google")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"idToken\":\"%s\"}".formatted(token)))
        .andExpect(status().isOk())
        .andReturn()
        .getResponse()
        .getContentAsString();
  }
}
