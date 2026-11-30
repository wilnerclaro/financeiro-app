package br.com.financeiro.api.integracao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

@DisplayName("Rendimento lançado pelo saldo da conta de investimento")
class RendimentoIntegracaoTest extends IntegracaoTest {

  private static final String URL = "/api/lancamentos-financeiros/rendimentos";

  private Sessao usuario;
  private UUID caixinha;
  private UUID rendimentoCaixinha;

  @BeforeEach
  void prepararDados() throws Exception {
    usuario = criarUsuario();
    caixinha = criarInvestimento(usuario, "Caixinha Itaú", "15000.00");
    rendimentoCaixinha = categoriaPadrao(usuario, "Rendimento caixinha");
  }

  @Test
  @DisplayName("lança a diferença como receita passiva paga e o saldo vira o informado")
  void lancaADiferenca() throws Exception {
    lancarRendimento(usuario, caixinha, rendimentoCaixinha, "15120.55", HOJE)
        .andExpect(status().isCreated())
        .andExpect(header().exists("Location"))
        .andExpect(jsonPath("$.descricao").value("Rendimento Caixinha Itaú"))
        .andExpect(jsonPath("$.tipo").value("RECEITA"))
        .andExpect(jsonPath("$.status").value("PAGO"))
        .andExpect(jsonPath("$.valor").value(120.55))
        .andExpect(jsonPath("$.dataCompetencia").value(HOJE.toString()))
        .andExpect(jsonPath("$.dataPagamento").value(HOJE.toString()));

    assertThat(saldoAtual(caixinha, usuario)).isEqualByComparingTo("15120.55");
  }

  @Test
  @DisplayName("o rendimento entra no Independenciômetro e o card mostra o total investido")
  void entraNoIndependenciometro() throws Exception {
    UUID banco = criarConta(usuario, "Banco", "1000.00");
    criarInvestimento(usuario, "CDB", "5000.00");
    UUID antigo = criarInvestimento(usuario, "Cofrinho antigo", "300.00");
    remover("/api/contas/" + antigo, usuario).andExpect(status().isNoContent());
    criarLancamento(
            usuario,
            banco,
            categoriaPadrao(usuario, "Supermercado"),
            "DESPESA",
            "500.00",
            HOJE,
            HOJE)
        .andExpect(status().isCreated());

    lancarRendimento(usuario, caixinha, rendimentoCaixinha, "15100.00", HOJE)
        .andExpect(status().isCreated());

    consultar("/api/dashboard-financeiro/inicio?ano=2026&mes=6", usuario)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.entrou").value(100.00))
        .andExpect(jsonPath("$.independenciometro.receitaPassiva").value(100.00))
        .andExpect(jsonPath("$.independenciometro.indice").value(0.2))
        .andExpect(jsonPath("$.independenciometro.totalInvestido").value(20100.00));
  }

  @Test
  @DisplayName("saldo menor ou igual ao atual não lança nada")
  void saldoMenorOuIgual() throws Exception {
    lancarRendimento(usuario, caixinha, rendimentoCaixinha, "14000.00", HOJE)
        .andExpect(status().isBadRequest())
        .andExpect(
            jsonPath("$.message")
                .value(
                    "O saldo informado é menor que o saldo atual. Se você tirou dinheiro da "
                        + "conta, registre uma transferência."));
    lancarRendimento(usuario, caixinha, rendimentoCaixinha, "15000.00", HOJE)
        .andExpect(status().isBadRequest())
        .andExpect(
            jsonPath("$.message")
                .value("O saldo informado é igual ao saldo atual. Não há rendimento para lançar."));

    assertThat(saldoAtual(caixinha, usuario)).isEqualByComparingTo("15000.00");
  }

  @Test
  @DisplayName("só aceita conta de investimento ativa")
  void soContaDeInvestimento() throws Exception {
    UUID banco = criarConta(usuario, "Banco", "1000.00");
    lancarRendimento(usuario, banco, rendimentoCaixinha, "1100.00", HOJE)
        .andExpect(status().isBadRequest())
        .andExpect(
            jsonPath("$.message")
                .value("Só é possível lançar rendimento em conta de investimento."));

    remover("/api/contas/" + caixinha, usuario).andExpect(status().isNoContent());
    lancarRendimento(usuario, caixinha, rendimentoCaixinha, "15100.00", HOJE)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("A conta informada está inativa."));
  }

  @Test
  @DisplayName("só aceita categoria de receita passiva")
  void soReceitaPassiva() throws Exception {
    String mensagem = "Escolha uma categoria de receita passiva para o rendimento.";
    lancarRendimento(usuario, caixinha, categoriaPadrao(usuario, "Salários"), "15100.00", HOJE)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value(mensagem));
    lancarRendimento(usuario, caixinha, categoriaPadrao(usuario, "Supermercado"), "15100.00", HOJE)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value(mensagem));
  }

  @Test
  @DisplayName("data futura e campos ausentes são recusados")
  void validacoes() throws Exception {
    lancarRendimento(usuario, caixinha, rendimentoCaixinha, "15100.00", HOJE.plusDays(1))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("A data de pagamento não pode ser futura."));
    postar(usuario, URL, "{}").andExpect(status().isBadRequest());

    assertThat(saldoAtual(caixinha, usuario)).isEqualByComparingTo("15000.00");
  }

  @Test
  @DisplayName("outro usuário não lança rendimento na conta nem com a categoria de A")
  void isolamentoEntreUsuarios() throws Exception {
    Sessao outro = criarUsuario();
    UUID caixinhaDoOutro = criarInvestimento(outro, "Caixinha", "100.00");

    lancarRendimento(
            outro, caixinha, categoriaPadrao(outro, "Rendimento caixinha"), "16000.00", HOJE)
        .andExpect(status().isNotFound());
    lancarRendimento(outro, caixinhaDoOutro, rendimentoCaixinha, "200.00", HOJE)
        .andExpect(status().isNotFound());

    assertThat(saldoAtual(caixinha, usuario)).isEqualByComparingTo(new BigDecimal("15000.00"));
    consultar("/api/dashboard-financeiro/inicio?ano=2026&mes=6", outro)
        .andExpect(jsonPath("$.independenciometro.totalInvestido").value(100.00));
  }

  private UUID criarInvestimento(Sessao dono, String nome, String saldoInicial) throws Exception {
    String corpo =
        """
        {"nome":"%s","tipo":"INVESTIMENTO","saldoInicial":%s}
        """
            .formatted(nome, saldoInicial);
    return idDe(postar(dono, "/api/contas", corpo).andExpect(status().isCreated()));
  }

  private ResultActions lancarRendimento(
      Sessao dono, UUID contaId, UUID categoriaId, String saldoInformado, LocalDate data)
      throws Exception {
    String corpo =
        """
        {"contaId":"%s","categoriaId":"%s","saldoInformado":%s,"data":"%s"}
        """
            .formatted(contaId, categoriaId, saldoInformado, data);
    return postar(dono, URL, corpo);
  }
}
