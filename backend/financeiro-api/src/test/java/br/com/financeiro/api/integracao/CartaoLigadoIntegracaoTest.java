package br.com.financeiro.api.integracao;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Cartão ligado à conta do banco")
class CartaoLigadoIntegracaoTest extends IntegracaoTest {

  private static final String URL = "/api/contas";
  private static final String CARTOES = URL + "?tipoConta=CARTAO_CREDITO";

  private Sessao usuario;

  @BeforeEach
  void prepararDados() throws Exception {
    usuario = criarUsuario();
  }

  @Test
  @DisplayName("a conta é criada com o cartão do banco já ligado")
  void criaContaComCartao() throws Exception {
    UUID conta =
        idDe(
            postar(
                    usuario,
                    URL,
                    """
                    {"nome":"Nubank","tipo":"CONTA_CORRENTE","saldoInicial":100,
                     "cartao":{"diaFechamento":23,"diaVencimento":1}}
                    """)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tipo").value("CONTA_CORRENTE"))
                .andExpect(jsonPath("$.contaPagamentoId").isEmpty()));

    consultar(CARTOES, usuario)
        .andExpect(jsonPath("$.content.length()").value(1))
        .andExpect(jsonPath("$.content[0].nome").value("Cartão Nubank"))
        .andExpect(jsonPath("$.content[0].saldoAtual").value(0))
        .andExpect(jsonPath("$.content[0].diaFechamento").value(23))
        .andExpect(jsonPath("$.content[0].diaVencimento").value(1))
        .andExpect(jsonPath("$.content[0].contaPagamentoId").value(conta.toString()));
  }

  @Test
  @DisplayName("editar a conta cria o cartão ou muda os dias do cartão que já está ligado")
  void editaContaCriandoEAjustandoCartao() throws Exception {
    UUID conta = criarConta(usuario, "Inter", "0");
    atualizar(
            usuario,
            URL + "/" + conta,
            corpoConta("Inter", "{\"diaFechamento\":10,\"diaVencimento\":20}"))
        .andExpect(status().isOk());
    atualizar(
            usuario,
            URL + "/" + conta,
            corpoConta("Inter", "{\"diaFechamento\":23,\"diaVencimento\":1}"))
        .andExpect(status().isOk());
    atualizar(usuario, URL + "/" + conta, corpoConta("Banco Inter", "null"))
        .andExpect(status().isOk());

    consultar(CARTOES, usuario)
        .andExpect(jsonPath("$.content.length()").value(1))
        .andExpect(jsonPath("$.content[0].nome").value("Cartão Inter"))
        .andExpect(jsonPath("$.content[0].diaFechamento").value(23))
        .andExpect(jsonPath("$.content[0].contaPagamentoId").value(conta.toString()));
    atualizar(
            usuario,
            URL + "/" + conta,
            """
            {"nome":"Banco Inter","tipo":"DINHEIRO"}
            """)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message", containsString("tem um cartão ligado")));
  }

  @Test
  @DisplayName("um cartão solto é ligado, trocado de conta e desligado pela edição")
  void ligaEDesligaCartaoExistente() throws Exception {
    UUID nubank = criarConta(usuario, "Nubank", "0");
    UUID inter = criarConta(usuario, "Inter", "0");
    UUID cartao = criarCartao(usuario, "Roxinho", 5, 12);

    atualizar(usuario, URL + "/" + cartao, corpoCartao("Roxinho", nubank))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.contaPagamentoId").value(nubank.toString()));
    atualizar(usuario, URL + "/" + cartao, corpoCartao("Roxinho", inter))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.contaPagamentoId").value(inter.toString()));
    atualizar(usuario, URL + "/" + cartao, corpoCartao("Roxinho", null))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.contaPagamentoId").isEmpty());
  }

  @Test
  @DisplayName("recusa ligação que não faz sentido")
  void recusaLigacoesInvalidas() throws Exception {
    UUID nubank = criarConta(usuario, "Nubank", "0");
    UUID cartao = criarCartao(usuario, "Roxinho", 5, 12);
    UUID outroCartao = criarCartao(usuario, "Platinum", 5, 12);
    UUID carteira =
        idDe(
            postar(
                    usuario,
                    URL,
                    """
                    {"nome":"Carteira","tipo":"DINHEIRO","saldoInicial":0}
                    """)
                .andExpect(status().isCreated()));

    postar(
            usuario,
            URL,
            """
            {"nome":"Reserva","tipo":"POUPANCA","saldoInicial":0,"contaPagamentoId":"%s"}
            """
                .formatted(nubank))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message", containsString("Só um cartão de crédito")));
    postar(
            usuario,
            URL,
            """
            {"nome":"Cofre","tipo":"DINHEIRO","saldoInicial":0,
             "cartao":{"diaFechamento":5,"diaVencimento":12}}
            """)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message", containsString("Só conta corrente ou poupança")));
    postar(
            usuario,
            URL,
            """
            {"nome":"Banco","tipo":"CONTA_CORRENTE","saldoInicial":0,
             "cartao":{"diaFechamento":5}}
            """)
        .andExpect(status().isBadRequest());
    atualizar(usuario, URL + "/" + cartao, corpoCartao("Roxinho", outroCartao))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message", containsString("corrente ou poupança")));
    atualizar(usuario, URL + "/" + cartao, corpoCartao("Roxinho", carteira))
        .andExpect(status().isBadRequest());
    atualizar(usuario, URL + "/" + cartao, corpoCartao("Roxinho", nubank))
        .andExpect(status().isOk());
    atualizar(usuario, URL + "/" + outroCartao, corpoCartao("Platinum", nubank))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("A conta Nubank já tem um cartão ligado."));
    atualizar(
            usuario,
            URL + "/" + nubank,
            corpoConta("Nubank", "{\"diaFechamento\":5,\"diaVencimento\":12}"))
        .andExpect(status().isOk());
    consultar(CARTOES, usuario).andExpect(jsonPath("$.content.length()").value(2));

    Sessao outro = criarUsuario();
    UUID cartaoDoOutro = criarCartao(outro, "Cartão", 5, 12);
    atualizar(outro, URL + "/" + cartaoDoOutro, corpoCartao("Cartão", nubank))
        .andExpect(status().isNotFound());
  }

  @Test
  @DisplayName("não cria o cartão quando o nome dele já existe")
  void recusaNomeDeCartaoRepetido() throws Exception {
    criarCartao(usuario, "Cartão Nubank", 5, 12);
    postar(
            usuario,
            URL,
            """
            {"nome":"Nubank","tipo":"CONTA_CORRENTE","saldoInicial":0,
             "cartao":{"diaFechamento":5,"diaVencimento":12}}
            """)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message", containsString("Já existe uma conta chamada")));
    consultar(URL, usuario).andExpect(jsonPath("$.content.length()").value(1));
  }

  @Test
  @DisplayName("reativar um cartão não deixa a conta com dois cartões ligados")
  void reativarCartaoRespeitaUmPorConta() throws Exception {
    UUID nubank = criarConta(usuario, "Nubank", "0");
    UUID antigo = criarCartao(usuario, "Antigo", 5, 12);
    atualizar(usuario, URL + "/" + antigo, corpoCartao("Antigo", nubank))
        .andExpect(status().isOk());
    remover(URL + "/" + antigo, usuario).andExpect(status().isNoContent());
    atualizar(
            usuario,
            URL + "/" + nubank,
            corpoConta("Nubank", "{\"diaFechamento\":5,\"diaVencimento\":12}"))
        .andExpect(status().isOk());

    ativar(URL + "/" + antigo + "/ativar", usuario)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("A conta Nubank já tem um cartão ligado."));
    ativar(URL + "/" + nubank + "/ativar", usuario).andExpect(status().isOk());
  }

  private static String corpoConta(String nome, String cartao) {
    return """
        {"nome":"%s","tipo":"CONTA_CORRENTE","cartao":%s}
        """
        .formatted(nome, cartao);
  }

  private static String corpoCartao(String nome, UUID contaPagamentoId) {
    return """
        {"nome":"%s","tipo":"CARTAO_CREDITO","diaFechamento":5,"diaVencimento":12,
         "contaPagamentoId":%s}
        """
        .formatted(nome, contaPagamentoId == null ? "null" : "\"" + contaPagamentoId + "\"");
  }
}
