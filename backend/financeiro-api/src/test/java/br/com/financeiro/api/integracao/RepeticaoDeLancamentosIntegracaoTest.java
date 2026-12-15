package br.com.financeiro.api.integracao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

@DisplayName("Repetir lançamentos nos próximos meses")
class RepeticaoDeLancamentosIntegracaoTest extends IntegracaoTest {

  private static final String URL = "/api/lancamentos-financeiros";

  private Sessao usuario;
  private UUID banco;
  private UUID aluguel;

  @BeforeEach
  void prepararDados() throws Exception {
    usuario = criarUsuario();
    banco = criarConta(usuario, "Banco", "5000.00");
    aluguel = categoriaPadrao(usuario, "Supermercado");
  }

  @Test
  @DisplayName("cria um lançamento a pagar por mês até o mês escolhido, todos no mesmo grupo")
  void repeteAtePrazo() throws Exception {
    String repeticao =
        repeticaoDe(
            repetir(banco, "1500.00", "2026-06-18", "2026-06-18", null, "2027-06")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDENTE"))
                .andExpect(jsonPath("$.dataVencimento").value("2026-06-18")));

    List<String> vencimentos = doGrupo(repeticao, "dataVencimento");
    assertThat(vencimentos).hasSize(13).startsWith("2026-06-18").endsWith("2027-06-18");
    assertThat(doGrupo(repeticao, "status")).containsOnly("PENDENTE");
    assertThat(saldoAtual(banco, usuario)).isEqualByComparingTo("5000.00");
  }

  @Test
  @DisplayName("o primeiro pode nascer pago; os seguintes ficam a pagar e o saldo muda uma vez")
  void primeiroPago() throws Exception {
    String repeticao =
        repeticaoDe(
            repetir(banco, "200.00", HOJE.toString(), null, HOJE.toString(), "2026-08")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PAGO")));

    assertThat(doGrupo(repeticao, "status")).containsExactly("PAGO", "PENDENTE", "PENDENTE");
    assertThat(doGrupo(repeticao, "dataCompetencia"))
        .containsExactly("2026-06-15", "2026-07-15", "2026-08-15");
    assertThat(saldoAtual(banco, usuario)).isEqualByComparingTo("4800.00");
  }

  @Test
  @DisplayName("dia 31 cai no último dia dos meses mais curtos")
  void diaTrintaEUm() throws Exception {
    String repeticao =
        repeticaoDe(repetir(banco, "90.00", "2026-07-31", "2026-07-31", null, "2026-09"));

    assertThat(doGrupo(repeticao, "dataVencimento"))
        .containsExactly("2026-07-31", "2026-08-31", "2026-09-30");
  }

  @Test
  @DisplayName("no cartão, cada repetição é uma compra no mesmo dia e cai na fatura do seu mês")
  void noCartao() throws Exception {
    UUID cartao = criarCartao(usuario, "Roxinho", 5, 12);

    String repeticao = repeticaoDe(repetir(cartao, "39.90", "2026-06-10", null, null, "2026-08"));

    assertThat(doGrupo(repeticao, "dataCompra"))
        .containsExactly("2026-06-10", "2026-07-10", "2026-08-10");
    assertThat(doGrupo(repeticao, "dataVencimento"))
        .containsExactly("2026-07-12", "2026-08-12", "2026-09-12");
  }

  @Test
  @DisplayName("repetir precisa terminar depois do primeiro mês, em até 24 meses, e não parcela")
  void validacoes() throws Exception {
    repetir(banco, "10.00", "2026-06-18", null, null, "2026-06")
        .andExpect(status().isBadRequest())
        .andExpect(
            jsonPath("$.message").value("Repetir até precisa ser um mês depois do lançamento."));
    repetir(banco, "10.00", "2026-06-18", null, null, "2028-07")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Dá para repetir por no máximo 24 meses."));
    repetir(banco, "10.00", "2026-06-18", null, null, "2028-06").andExpect(status().isCreated());

    UUID cartao = criarCartao(usuario, "Roxinho", 5, 12);
    postar(
            usuario,
            URL,
            """
            {"contaId":"%s","categoriaId":"%s","descricao":"Curso","tipo":"DESPESA",
             "valor":100,"dataCompetencia":"2026-06-10","parcelas":3,"repetirAte":"2026-09"}
            """
                .formatted(cartao, aluguel))
        .andExpect(status().isBadRequest())
        .andExpect(
            jsonPath("$.message").value("Escolha parcelar ou repetir; os dois juntos não dá."));
  }

  @Test
  @DisplayName("cancelar os próximos cancela este e os seguintes a pagar, sem mexer nos pagos")
  void cancelarProximos() throws Exception {
    String repeticao =
        repeticaoDe(repetir(banco, "100.00", HOJE.toString(), null, HOJE.toString(), "2026-10"));
    List<String> ids = doGrupo(repeticao, "id");

    alterar(usuario, URL + "/" + ids.get(2) + "/cancelar-proximos", "")
        .andExpect(status().isNoContent());

    assertThat(doGrupo(repeticao, "status"))
        .containsExactly("PAGO", "PENDENTE", "CANCELADO", "CANCELADO", "CANCELADO");
    assertThat(saldoAtual(banco, usuario)).isEqualByComparingTo("4900.00");

    alterar(usuario, URL + "/" + ids.get(4) + "/cancelar-proximos", "")
        .andExpect(status().isBadRequest())
        .andExpect(
            jsonPath("$.message")
                .value("Não há lançamentos a pagar para cancelar nesta repetição."));
  }

  @Test
  @DisplayName("cancelar os próximos só vale para lançamento repetido e só do próprio usuário")
  void cancelarProximosIsolado() throws Exception {
    UUID avulso =
        idDe(
            criarLancamento(usuario, banco, aluguel, "DESPESA", "10.00", HOJE, null)
                .andExpect(status().isCreated()));
    alterar(usuario, URL + "/" + avulso + "/cancelar-proximos", "")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Este lançamento não foi criado com Repetir."));

    String repeticao = repeticaoDe(repetir(banco, "100.00", "2026-06-18", null, null, "2026-08"));
    String primeiro = doGrupo(repeticao, "id").getFirst();
    Sessao intruso = criarUsuario();

    alterar(intruso, URL + "/" + primeiro + "/cancelar-proximos", "")
        .andExpect(status().isNotFound());
    consultar(URL + "?size=50", intruso).andExpect(jsonPath("$.content", hasSize(0)));
    assertThat(doGrupo(repeticao, "status")).containsOnly("PENDENTE");
  }

  @Test
  @DisplayName("pagar aceita o valor real, como numa conta de luz, e o saldo sai por ele")
  void pagarComValorReal() throws Exception {
    UUID luz =
        idDe(
            criarLancamento(usuario, banco, aluguel, "DESPESA", "180.00", HOJE, null)
                .andExpect(status().isCreated()));

    alterar(
            usuario,
            URL + "/" + luz + "/pagar",
            "{\"dataPagamento\":\"%s\",\"valor\":203.47}".formatted(HOJE))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.valor").value(203.47))
        .andExpect(jsonPath("$.status").value("PAGO"));

    assertThat(saldoAtual(banco, usuario)).isEqualByComparingTo(new BigDecimal("4796.53"));
  }

  private ResultActions repetir(
      UUID conta,
      String valor,
      String competencia,
      String vencimento,
      String pagamento,
      String repetirAte)
      throws Exception {
    return postar(
        usuario,
        URL,
        """
        {"contaId":"%s","categoriaId":"%s","descricao":"Aluguel","tipo":"DESPESA","valor":%s,
         "dataCompetencia":"%s","dataVencimento":%s,"dataPagamento":%s,"repetirAte":"%s"}
        """
            .formatted(
                conta,
                aluguel,
                valor,
                competencia,
                textoOuNulo(vencimento),
                textoOuNulo(pagamento),
                repetirAte));
  }

  private static String textoOuNulo(String data) {
    return data == null ? "null" : "\"" + data + "\"";
  }

  private static String repeticaoDe(ResultActions resultado) throws Exception {
    String json =
        resultado.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
    String repeticao = JsonPath.read(json, "$.repeticaoId");
    assertThat(repeticao).isNotBlank();
    return repeticao;
  }

  private List<String> doGrupo(String repeticao, String campo) throws Exception {
    String json =
        consultar(URL + "?size=100&sort=dataCompetencia,asc", usuario)
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    List<Object> valores =
        JsonPath.read(json, "$.content[?(@.repeticaoId == '" + repeticao + "')]." + campo);
    return valores.stream().map(String::valueOf).toList();
  }
}
