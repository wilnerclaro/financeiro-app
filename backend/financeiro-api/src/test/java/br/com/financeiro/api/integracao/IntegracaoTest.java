package br.com.financeiro.api.integracao;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.financeiro.api.TestcontainersConfiguration;
import br.com.financeiro.api.common.email.MensagemDeEmail;
import br.com.financeiro.api.common.exception.NaoAutenticadoException;
import br.com.financeiro.api.security.GooglePropriedades;
import br.com.financeiro.api.security.IdentidadeGoogle;
import br.com.financeiro.api.security.VerificadorTokenGoogle;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest(
    properties = {
      IntegracaoTest.SEGREDO_JWT_DE_TESTE,
      IntegracaoTest.GOOGLE_DE_TESTE,
      IntegracaoTest.LOGIN_POR_IP_SEM_LIMITE,
      IntegracaoTest.CADASTRO_POR_IP_SEM_LIMITE,
      IntegracaoTest.GOOGLE_POR_IP_SEM_LIMITE,
      IntegracaoTest.RENOVACAO_POR_IP_SEM_LIMITE,
      IntegracaoTest.ESQUECI_SENHA_POR_IP_SEM_LIMITE,
      IntegracaoTest.REDEFINICAO_POR_IP_SEM_LIMITE,
      IntegracaoTest.CONFIRMACAO_POR_IP_SEM_LIMITE
    })
@AutoConfigureMockMvc
@Import({
  TestcontainersConfiguration.class,
  IntegracaoTest.RelogioFixo.class,
  IntegracaoTest.GoogleSimulado.class,
  IntegracaoTest.CaixaDeEmails.class
})
abstract class IntegracaoTest {

  static final String SEGREDO_JWT_DE_TESTE =
      "app.jwt.segredo=segredo-apenas-para-testes-com-mais-de-32-bytes";

  static final String GOOGLE_DE_TESTE = "app.google.client-id=client-id-de-teste";

  static final String LOGIN_POR_IP_SEM_LIMITE = "app.tentativas.login-por-ip.maximo=1000000";

  static final String CADASTRO_POR_IP_SEM_LIMITE = "app.tentativas.cadastro-por-ip.maximo=1000000";

  static final String GOOGLE_POR_IP_SEM_LIMITE = "app.tentativas.google-por-ip.maximo=1000000";

  static final String RENOVACAO_POR_IP_SEM_LIMITE =
      "app.tentativas.renovacao-por-ip.maximo=1000000";

  static final String ESQUECI_SENHA_POR_IP_SEM_LIMITE =
      "app.tentativas.esqueci-senha-por-ip.maximo=1000000";

  static final String REDEFINICAO_POR_IP_SEM_LIMITE =
      "app.tentativas.redefinicao-por-ip.maximo=1000000";

  static final String CONFIRMACAO_POR_IP_SEM_LIMITE =
      "app.tentativas.confirmacao-por-ip.maximo=1000000";

  static final String ASSUNTO_CONFIRMACAO = "Confirme seu e-mail";

  static final String ASSUNTO_NOVA_SENHA = "Crie uma nova senha";

  static final Map<String, MensagemDeEmail> EMAILS_ENVIADOS = new ConcurrentHashMap<>();

  static final Map<String, IdentidadeGoogle> TOKENS_GOOGLE = new ConcurrentHashMap<>();

  static final LocalDate HOJE = LocalDate.of(2026, 6, 15);

  static final String SENHA_PADRAO = "senha-forte-123";

  @Autowired protected MockMvc mockMvc;

  record Sessao(UUID id, String email, String accessToken, String refreshToken) {

    String bearer() {
      return "Bearer " + accessToken;
    }
  }

  @TestConfiguration(proxyBeanMethods = false)
  static class RelogioFixo {

    @Bean
    @Primary
    Clock relogioFixo() {
      ZoneId fuso = ZoneId.of("America/Sao_Paulo");
      return Clock.fixed(HOJE.atStartOfDay(fuso).plusHours(12).toInstant(), fuso);
    }
  }

  @TestConfiguration(proxyBeanMethods = false)
  static class GoogleSimulado {

    @Bean
    @Primary
    VerificadorTokenGoogle verificadorGoogleSimulado(Clock clock) {
      return new VerificadorTokenGoogle(new GooglePropriedades(null, null), clock) {
        @Override
        public IdentidadeGoogle verificar(String idToken) {
          return Optional.ofNullable(TOKENS_GOOGLE.get(idToken))
              .orElseThrow(() -> new NaoAutenticadoException("Token do Google recusado."));
        }
      };
    }
  }

  @TestConfiguration(proxyBeanMethods = false)
  static class CaixaDeEmails {

    @EventListener
    void guardar(MensagemDeEmail mensagem) {
      EMAILS_ENVIADOS.put(chaveDoEmail(mensagem.para(), mensagem.assunto()), mensagem);
    }
  }

  private static String chaveDoEmail(String para, String assunto) {
    return assunto + " para " + para;
  }

  protected static MensagemDeEmail emailRecebido(String para, String assunto) {
    return EMAILS_ENVIADOS.get(chaveDoEmail(para, assunto));
  }

  protected static String tokenDoLink(MensagemDeEmail email) {
    String marcador = "#token=";
    String texto = email.texto();
    int inicio = texto.indexOf(marcador) + marcador.length();
    int fim = texto.indexOf('\n', inicio);
    return texto.substring(inicio, fim).trim();
  }

  protected ResultActions confirmarEmail(String token) throws Exception {
    return mockMvc.perform(
        post("/api/auth/confirmar-email")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"token\":\"%s\"}".formatted(token)));
  }

  protected Sessao criarUsuario() throws Exception {
    return cadastrar(UUID.randomUUID() + "@teste.local");
  }

  protected Sessao cadastrar(String email) throws Exception {
    String corpo =
        """
        {"nome":"Usuário de teste","email":"%s","senha":"%s"}
        """
            .formatted(email, SENHA_PADRAO);
    String json =
        mockMvc
            .perform(
                post("/api/auth/cadastro").contentType(MediaType.APPLICATION_JSON).content(corpo))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return sessaoDe(json);
  }

  protected static Sessao sessaoDe(String json) {
    return new Sessao(
        UUID.fromString(JsonPath.read(json, "$.usuario.id")),
        JsonPath.read(json, "$.usuario.email"),
        JsonPath.read(json, "$.accessToken"),
        JsonPath.read(json, "$.refreshToken"));
  }

  protected UUID criarConta(Sessao usuario, String nome, String saldoInicial) throws Exception {
    String corpo =
        """
        {"nome":"%s","tipo":"CONTA_CORRENTE","saldoInicial":%s}
        """
            .formatted(nome, saldoInicial);
    return idDe(postar(usuario, "/api/contas", corpo).andExpect(status().isCreated()));
  }

  protected UUID criarCategoria(Sessao usuario, String nome, String tipo, UUID categoriaPaiId)
      throws Exception {
    String pai = categoriaPaiId == null ? "null" : "\"" + categoriaPaiId + "\"";
    String corpo =
        """
        {"nome":"%s","tipo":"%s","categoriaPaiId":%s}
        """
            .formatted(nome, tipo, pai);
    return idDe(postar(usuario, "/api/categorias", corpo).andExpect(status().isCreated()));
  }

  protected ResultActions criarLancamento(
      Sessao usuario,
      UUID contaId,
      UUID categoriaId,
      String tipo,
      String valor,
      LocalDate dataVencimento,
      LocalDate dataPagamento)
      throws Exception {
    return postar(
        usuario,
        "/api/lancamentos-financeiros",
        corpoLancamento(contaId, categoriaId, tipo, valor, dataVencimento, dataPagamento));
  }

  protected String corpoLancamento(
      UUID contaId,
      UUID categoriaId,
      String tipo,
      String valor,
      LocalDate dataVencimento,
      LocalDate dataPagamento) {
    return corpoLancamento(contaId, categoriaId, tipo, valor, HOJE, dataVencimento, dataPagamento);
  }

  protected ResultActions criarLancamentoEm(
      Sessao usuario,
      UUID contaId,
      UUID categoriaId,
      String tipo,
      String valor,
      LocalDate dataCompetencia,
      LocalDate dataVencimento,
      LocalDate dataPagamento)
      throws Exception {
    return postar(
        usuario,
        "/api/lancamentos-financeiros",
        corpoLancamento(
            contaId, categoriaId, tipo, valor, dataCompetencia, dataVencimento, dataPagamento));
  }

  protected String corpoLancamento(
      UUID contaId,
      UUID categoriaId,
      String tipo,
      String valor,
      LocalDate dataCompetencia,
      LocalDate dataVencimento,
      LocalDate dataPagamento) {
    return """
        {"contaId":"%s","categoriaId":"%s","descricao":"Lançamento de teste",
         "tipo":"%s","valor":%s,"dataCompetencia":"%s","dataVencimento":%s,"dataPagamento":%s}
        """
        .formatted(
            contaId,
            categoriaId,
            tipo,
            valor,
            dataCompetencia,
            textoOuNull(dataVencimento),
            textoOuNull(dataPagamento));
  }

  protected ResultActions criarCompraParcelada(
      Sessao usuario,
      UUID contaId,
      UUID categoriaId,
      String tipo,
      String valor,
      LocalDate dataCompra,
      int parcelas,
      LocalDate dataPagamento)
      throws Exception {
    return postar(
        usuario,
        "/api/lancamentos-financeiros",
        """
        {"contaId":"%s","categoriaId":"%s","descricao":"Geladeira","tipo":"%s","valor":%s,
         "dataCompetencia":"%s","dataPagamento":%s,"parcelas":%d}
        """
            .formatted(
                contaId,
                categoriaId,
                tipo,
                valor,
                dataCompra,
                textoOuNull(dataPagamento),
                parcelas));
  }

  protected UUID categoriaPadrao(Sessao usuario, String nome) throws Exception {
    String json =
        mockMvc
            .perform(autenticado(get("/api/categorias"), usuario).param("size", "200"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    java.util.List<String> ids = JsonPath.read(json, "$.content[?(@.nome == '" + nome + "')].id");
    if (ids.size() != 1) {
      throw new IllegalStateException("Categoria padrão ambígua ou ausente: " + nome);
    }
    return UUID.fromString(ids.getFirst());
  }

  protected UUID criarCartao(Sessao usuario, String nome, int diaFechamento, int diaVencimento)
      throws Exception {
    String corpo =
        """
        {"nome":"%s","tipo":"CARTAO_CREDITO","saldoInicial":0,
         "diaFechamento":%d,"diaVencimento":%d}
        """
            .formatted(nome, diaFechamento, diaVencimento);
    return idDe(postar(usuario, "/api/contas", corpo).andExpect(status().isCreated()));
  }

  protected BigDecimal saldoAtual(UUID contaId, Sessao usuario) throws Exception {
    String json =
        consultar("/api/contas/" + contaId, usuario)
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return new BigDecimal(JsonPath.read(json, "$.saldoAtual").toString());
  }

  protected ResultActions postar(Sessao usuario, String url, String corpo) throws Exception {
    return mockMvc.perform(comCorpo(post(url), usuario, corpo));
  }

  protected ResultActions atualizar(Sessao usuario, String url, String corpo) throws Exception {
    return mockMvc.perform(comCorpo(put(url), usuario, corpo));
  }

  protected ResultActions alterar(Sessao usuario, String url, String corpo) throws Exception {
    return mockMvc.perform(comCorpo(patch(url), usuario, corpo));
  }

  protected ResultActions consultar(String url, Sessao usuario) throws Exception {
    return mockMvc.perform(autenticado(get(url), usuario));
  }

  protected ResultActions remover(String url, Sessao usuario) throws Exception {
    return mockMvc.perform(autenticado(delete(url), usuario));
  }

  protected ResultActions ativar(String url, Sessao usuario) throws Exception {
    return mockMvc.perform(autenticado(patch(url), usuario));
  }

  protected static MockHttpServletRequestBuilder autenticado(
      MockHttpServletRequestBuilder requisicao, Sessao usuario) {
    return requisicao.header(HttpHeaders.AUTHORIZATION, usuario.bearer());
  }

  protected static UUID idDe(ResultActions resultado) throws Exception {
    String json = resultado.andReturn().getResponse().getContentAsString();
    return UUID.fromString(JsonPath.read(json, "$.id"));
  }

  private static MockHttpServletRequestBuilder comCorpo(
      MockHttpServletRequestBuilder requisicao, Sessao usuario, String corpo) {
    return autenticado(requisicao, usuario).contentType(MediaType.APPLICATION_JSON).content(corpo);
  }

  private static String textoOuNull(LocalDate data) {
    return data == null ? "null" : "\"" + data + "\"";
  }
}
