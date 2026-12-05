package br.com.financeiro.api.integracao;

import static br.com.financeiro.api.importacao.OfxDeTeste.documento;
import static br.com.financeiro.api.importacao.OfxDeTeste.transacao;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.financeiro.api.importacao.PdfDeTeste;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

class ImportacaoExtratoIntegracaoTest extends IntegracaoTest {
  @Test
  void deveImportarUmaVezAtualizandoSaldoEDataBancaria() throws Exception {
    Sessao usuario = criarUsuario();
    UUID conta = criarConta(usuario, "Banco", "100");
    UUID categoria = criarCategoria(usuario, "Compras", "DESPESA", null);
    String arquivo = documento(transacao("001", "-15.0000"));
    String id = identificador(usuario, conta, arquivo, 0);
    String selecoes = "[" + selecao(id, categoria) + "]";
    confirmar(usuario, conta, arquivo, selecoes)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.importados").value(1));
    assertThat(saldoAtual(conta, usuario)).isEqualByComparingTo("85");
    revisar(usuario, conta, arquivo).andExpect(jsonPath("$.itens[0].jaImportado").value(true));
    confirmar(usuario, conta, arquivo, selecoes)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.importados").value(0))
        .andExpect(jsonPath("$.ignorados").value(1));
    assertThat(saldoAtual(conta, usuario)).isEqualByComparingTo("85");
    consultar("/api/lancamentos-financeiros", usuario)
        .andExpect(jsonPath("$.content[0].dataPagamento").value("2026-06-10"))
        .andExpect(jsonPath("$.content[0].valor").value(15));
  }

  @Test
  void devePermitirImportarDeNovoOQueFoiCancelado() throws Exception {
    Sessao usuario = criarUsuario();
    UUID conta = criarConta(usuario, "Banco", "100");
    UUID categoria = criarCategoria(usuario, "Compras", "DESPESA", null);
    String arquivo = documento(transacao("001", "-15.0000"));
    String selecoes = "[" + selecao(identificador(usuario, conta, arquivo, 0), categoria) + "]";
    confirmar(usuario, conta, arquivo, selecoes).andExpect(status().isOk());
    String lista =
        consultar("/api/lancamentos-financeiros", usuario)
            .andReturn()
            .getResponse()
            .getContentAsString();
    String cancelado = JsonPath.read(lista, "$.content[0].id");
    remover("/api/lancamentos-financeiros/" + cancelado, usuario).andExpect(status().isNoContent());

    revisar(usuario, conta, arquivo)
        .andExpect(jsonPath("$.itens[0].jaImportado").value(false))
        .andExpect(jsonPath("$.itens[0].possivelDuplicado").value(false));
    confirmar(usuario, conta, arquivo, selecoes)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.importados").value(1));

    assertThat(saldoAtual(conta, usuario)).isEqualByComparingTo("85");
    revisar(usuario, conta, arquivo).andExpect(jsonPath("$.itens[0].jaImportado").value(true));
    consultar("/api/lancamentos-financeiros?status=PAGO", usuario)
        .andExpect(jsonPath("$.content.length()").value(1));
    consultar("/api/lancamentos-financeiros?status=CANCELADO", usuario)
        .andExpect(jsonPath("$.content[0].id").value(cancelado));
  }

  @Test
  void deveReverterLoteInteiroQuandoSegundaCategoriaPertenceAOutroUsuario() throws Exception {
    Sessao usuario = criarUsuario();
    Sessao outro = criarUsuario();
    UUID conta = criarConta(usuario, "Banco", "100");
    UUID categoria = criarCategoria(usuario, "Compras", "DESPESA", null);
    UUID estrangeira = criarCategoria(outro, "Compras", "DESPESA", null);
    String arquivo = documento(transacao("001", "-15") + transacao("002", "-20"));
    String primeiro = identificador(usuario, conta, arquivo, 0);
    String segundo = identificador(usuario, conta, arquivo, 1);
    confirmar(
            usuario,
            conta,
            arquivo,
            "[" + selecao(primeiro, categoria) + "," + selecao(segundo, estrangeira) + "]")
        .andExpect(status().isNotFound());
    assertThat(saldoAtual(conta, usuario)).isEqualByComparingTo("100");
    revisar(usuario, conta, arquivo)
        .andExpect(jsonPath("$.itens[0].jaImportado").value(false))
        .andExpect(jsonPath("$.itens[1].jaImportado").value(false));
    consultar("/api/lancamentos-financeiros", usuario)
        .andExpect(jsonPath("$.content.length()").value(0));
    revisar(outro, conta, arquivo).andExpect(status().isNotFound());
  }

  @Test
  void deveValidarSelecoesEConta() throws Exception {
    Sessao usuario = criarUsuario();
    UUID conta = criarConta(usuario, "Banco", "100");
    UUID categoria = criarCategoria(usuario, "Compras", "DESPESA", null);
    String arquivo = documento(transacao("001", "-15"));
    String item = selecao(identificador(usuario, conta, arquivo, 0), categoria);
    for (String invalida :
        new String[] {
          "[]",
          "null",
          "{",
          "[null]",
          "[" + item + "," + item + "]",
          "[" + selecao("desconhecido", categoria) + "]"
        }) {
      confirmar(usuario, conta, arquivo, invalida).andExpect(status().isBadRequest());
    }
    UUID cartao = criarCartao(usuario, "Cartão", 10, 20);
    revisar(usuario, cartao, arquivo).andExpect(status().isBadRequest());
    mockMvc
        .perform(
            multipart("/api/importacoes/revisar")
                .param("contaId", conta.toString())
                .header(HttpHeaders.AUTHORIZATION, usuario.bearer()))
        .andExpect(status().isBadRequest());
    assertThat(saldoAtual(conta, usuario)).isEqualByComparingTo("100");
  }

  @Test
  void deveMarcarComoPossivelDuplicadoOQueJaFoiLancadoAMao() throws Exception {
    Sessao usuario = criarUsuario();
    UUID conta = criarConta(usuario, "Banco", "100");
    UUID categoria = criarCategoria(usuario, "Compras", "DESPESA", null);
    LocalDate dia = LocalDate.of(2026, 6, 10);
    criarLancamentoEm(usuario, conta, categoria, "DESPESA", "15", dia, dia, dia)
        .andExpect(status().isCreated());
    String arquivo =
        documento(transacao("001", "-15") + transacao("002", "-15") + transacao("003", "-20"));
    revisar(usuario, conta, arquivo)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.formato").value("OFX"))
        .andExpect(jsonPath("$.itens[0].possivelDuplicado").value(true))
        .andExpect(jsonPath("$.itens[1].possivelDuplicado").value(false))
        .andExpect(jsonPath("$.itens[2].possivelDuplicado").value(false));
  }

  @Test
  void deveLerPdfDoItauEAvisarQueOCsvDoSantanderJaFoiLancado() throws Exception {
    Sessao usuario = criarUsuario();
    UUID conta = criarConta(usuario, "Banco", "100");
    UUID categoria = criarCategoria(usuario, "Compras", "DESPESA", null);
    byte[] pdf =
        PdfDeTeste.pdf(
            "Extrato conta corrente",
            "Lançamentos",
            "Data Lançamentos Descrição Valor (R$) Saldo (R$)",
            "10/06/2026 COMPRA DÉBITO PADARIA EXEMPLO -15,00",
            "09/06/2026 PIX RECEBIDO EMPRESA EXEMPLO 1.000,00",
            "Consulte itau.com.br");
    String json =
        enviar(usuario, conta, "extrato.pdf", pdf)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.formato").value("PDF"))
            .andExpect(jsonPath("$.banco").value("Itaú"))
            .andExpect(jsonPath("$.itens.length()").value(2))
            .andExpect(jsonPath("$.itens[0].descricao").value("COMPRA DÉBITO PADARIA EXEMPLO"))
            .andExpect(jsonPath("$.itens[1].tipo").value("RECEITA"))
            .andReturn()
            .getResponse()
            .getContentAsString();
    String id = JsonPath.read(json, "$.itens[0].identificador");
    mockMvc
        .perform(
            multipart("/api/importacoes/confirmar")
                .file(new MockMultipartFile("arquivo", "extrato.pdf", "application/pdf", pdf))
                .param("contaId", conta.toString())
                .param("selecoes", "[" + selecao(id, categoria) + "]")
                .header(HttpHeaders.AUTHORIZATION, usuario.bearer()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.importados").value(1));
    assertThat(saldoAtual(conta, usuario)).isEqualByComparingTo("85");

    byte[] csv =
        ("\uFEFFExtrato de conta corrente\nLançamentos:\nData;Descrição;Detalhe;Valor;Saldo\n"
                + "10/06/2026;Compra cartao deb mc;Padaria Exemplo;-R$ 15,00;R$ 85,00\n")
            .getBytes(StandardCharsets.UTF_8);
    enviar(usuario, conta, "extrato.csv", csv)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.formato").value("CSV"))
        .andExpect(jsonPath("$.banco").value("Santander"))
        .andExpect(jsonPath("$.itens[0].jaImportado").value(false))
        .andExpect(jsonPath("$.itens[0].possivelDuplicado").value(true));
  }

  @Test
  void deveRecusarFormatoDesconhecidoEBancoSemLeitor() throws Exception {
    Sessao usuario = criarUsuario();
    UUID conta = criarConta(usuario, "Banco", "100");
    enviar(usuario, conta, "extrato.txt", "texto".getBytes(StandardCharsets.UTF_8))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message", containsString("OFX, CSV ou PDF")));
    enviar(usuario, conta, "extrato.pdf", PdfDeTeste.pdf("BANCO SEM LEITOR", "10/06/2026"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message", containsString("PDF deste banco")));
    enviar(
            usuario,
            conta,
            "extrato.csv",
            "Data;Valor\n10/06/2026;-15".getBytes(StandardCharsets.UTF_8))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message", containsString("CSV deste banco")));
    enviar(usuario, conta, "extrato.ofx", new byte[0]).andExpect(status().isBadRequest());
  }

  @Test
  void deveSerializarConfirmacoesConcorrentesNaMesmaConta() throws Exception {
    Sessao usuario = criarUsuario();
    UUID conta = criarConta(usuario, "Banco", "100");
    UUID categoria = criarCategoria(usuario, "Compras", "DESPESA", null);
    String arquivo = documento(transacao("001", "-15"));
    String selecoes = "[" + selecao(identificador(usuario, conta, arquivo, 0), categoria) + "]";
    try (var executor = Executors.newFixedThreadPool(2)) {
      var primeiro =
          executor.submit(
              () -> confirmar(usuario, conta, arquivo, selecoes).andExpect(status().isOk()));
      var segundo =
          executor.submit(
              () -> confirmar(usuario, conta, arquivo, selecoes).andExpect(status().isOk()));
      primeiro.get();
      segundo.get();
    }
    assertThat(saldoAtual(conta, usuario)).isEqualByComparingTo("85");
    consultar("/api/lancamentos-financeiros", usuario)
        .andExpect(jsonPath("$.content.length()").value(1));
  }

  @Test
  void deveImportarFaturaDoInterNoCartaoComTodasAsComprasNaFaturaDoPdf() throws Exception {
    Sessao usuario = criarUsuario();
    UUID banco = criarConta(usuario, "Banco", "100");
    byte[] faturaSemCartao =
        faturaInter("20/06/2026", "05 de jun. 2026 PADARIA EXEMPLO - R$ 1.015,90");
    enviar(usuario, banco, "fatura.pdf", faturaSemCartao)
        .andExpect(status().isBadRequest())
        .andExpect(
            jsonPath("$.message")
                .value(
                    "Este arquivo é a fatura do cartão Inter, e Banco não é um cartão. Cadastre"
                        + " o cartão em Contas: edite a conta do banco e marque que ela tem"
                        + " cartão de crédito."));
    UUID cartao = criarCartao(usuario, "Cartão Inter", 10, 20);
    UUID categoria = criarCategoria(usuario, "Compras", "DESPESA", null);
    LocalDate diaDaPadaria = LocalDate.of(2026, 6, 5);
    criarLancamentoEm(usuario, cartao, categoria, "DESPESA", "1015.90", diaDaPadaria, null, null)
        .andExpect(status().isCreated());
    byte[] fatura =
        faturaInter(
            "20/06/2026",
            "02 de jun. 2026 PAGAMENTO ON LINE - + R$ 500,00",
            "12 de mar. 2026 LOJA EXEMPLO (Parcela 04 de 05) - R$ 50,00",
            "05 de jun. 2026 PADARIA EXEMPLO - R$ 1.015,90",
            "06 de jun. 2026 MERCADO EXEMPLO - R$ 30,00");

    enviar(usuario, banco, "fatura.pdf", fatura)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message", containsString("Em Conta de destino, escolha o cartão")));
    String json =
        enviar(usuario, cartao, "fatura.pdf", fatura)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.banco").value("Inter"))
            .andExpect(jsonPath("$.vencimentoDaFatura").value("2026-06-20"))
            .andExpect(jsonPath("$.itens.length()").value(4))
            .andExpect(jsonPath("$.itens[0].importavel").value(false))
            .andExpect(jsonPath("$.itens[0].motivo", containsString("Pagar fatura")))
            .andExpect(jsonPath("$.itens[1].data").value("2026-03-12"))
            .andExpect(jsonPath("$.itens[1].possivelDuplicado").value(false))
            .andExpect(jsonPath("$.itens[2].possivelDuplicado").value(true))
            .andExpect(jsonPath("$.itens[3].possivelDuplicado").value(false))
            .andReturn()
            .getResponse()
            .getContentAsString();
    String parcela = JsonPath.read(json, "$.itens[1].identificador");
    String mercado = JsonPath.read(json, "$.itens[3].identificador");
    String pagamento = JsonPath.read(json, "$.itens[0].identificador");

    confirmarArquivo(usuario, cartao, fatura, "[" + selecao(pagamento, categoria) + "]")
        .andExpect(status().isBadRequest());
    confirmarArquivo(usuario, banco, fatura, "[" + selecao(parcela, categoria) + "]")
        .andExpect(status().isBadRequest());
    confirmarArquivo(
            usuario,
            cartao,
            fatura,
            "[" + selecao(parcela, categoria) + "," + selecao(mercado, categoria) + "]")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.importados").value(2))
        .andExpect(jsonPath("$.parcelasFuturas").value(1));

    assertThat(saldoAtual(cartao, usuario)).isEqualByComparingTo("0");
    assertThat(saldoAtual(banco, usuario)).isEqualByComparingTo("100");
    consultar("/api/lancamentos-financeiros/faturas?contaId=" + cartao + "&ano=2026&mes=6", usuario)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.total").value(1095.90))
        .andExpect(jsonPath("$.lancamentos.length()").value(3))
        .andExpect(
            jsonPath("$.lancamentos[?(@.dataCompra == '2026-03-12')].dataVencimento")
                .value("2026-06-20"))
        .andExpect(
            jsonPath("$.lancamentos[?(@.dataCompra == '2026-03-12')].status").value("PENDENTE"))
        .andExpect(
            jsonPath("$.lancamentos[?(@.dataCompra == '2026-03-12')].observacao")
                .value("Importado de fatura PDF"));

    enviar(usuario, cartao, "fatura.pdf", fatura)
        .andExpect(jsonPath("$.itens[1].jaImportado").value(true))
        .andExpect(jsonPath("$.itens[3].jaImportado").value(true));
    enviar(
            usuario,
            cartao,
            "fatura-julho.pdf",
            faturaInter("20/07/2026", "12 de mar. 2026 LOJA EXEMPLO (Parcela 05 de 05) - R$ 50,00"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.itens[0].jaImportado").value(false))
        .andExpect(jsonPath("$.itens[0].possivelDuplicado").value(true));
  }

  @Test
  void deveCriarAsProximasParcelasSemRepetirAsQueJaExistem() throws Exception {
    Sessao usuario = criarUsuario();
    UUID cartao = criarCartao(usuario, "Cartão Inter", 10, 20);
    UUID categoria = criarCategoria(usuario, "Compras", "DESPESA", null);
    byte[] julho =
        faturaInter("20/07/2026", "12 de abr. 2026 LOJA NOVA (Parcela 03 de 04) - R$ 50,00");

    String revisao =
        enviar(usuario, cartao, "fatura-julho.pdf", julho)
            .andReturn()
            .getResponse()
            .getContentAsString();
    String terceira = JsonPath.read(revisao, "$.itens[0].identificador");
    confirmarArquivo(usuario, cartao, julho, "[" + selecao(terceira, categoria) + "]")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.importados").value(1))
        .andExpect(jsonPath("$.parcelasFuturas").value(1));

    consultar("/api/lancamentos-financeiros/faturas?contaId=" + cartao + "&ano=2026&mes=8", usuario)
        .andExpect(jsonPath("$.total").value(50.00))
        .andExpect(jsonPath("$.lancamentos[0].descricao").value("LOJA NOVA (Parcela 04 de 04)"))
        .andExpect(jsonPath("$.lancamentos[0].dataCompra").value("2026-04-12"))
        .andExpect(jsonPath("$.lancamentos[0].status").value("PENDENTE"))
        .andExpect(
            jsonPath("$.lancamentos[0].observacao")
                .value("Parcela criada pela importação da fatura PDF"));

    byte[] junho =
        faturaInter("20/06/2026", "12 de abr. 2026 LOJA NOVA (Parcela 02 de 04) - R$ 50,01");
    revisao =
        enviar(usuario, cartao, "fatura-junho.pdf", junho)
            .andExpect(jsonPath("$.itens[0].possivelDuplicado").value(false))
            .andReturn()
            .getResponse()
            .getContentAsString();
    String segunda = JsonPath.read(revisao, "$.itens[0].identificador");
    confirmarArquivo(usuario, cartao, junho, "[" + selecao(segunda, categoria) + "]")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.importados").value(1))
        .andExpect(jsonPath("$.parcelasFuturas").value(0));

    enviar(
            usuario,
            cartao,
            "fatura-agosto.pdf",
            faturaInter("20/08/2026", "12 de abr. 2026 LOJA NOVA (Parcela 04 de 04) - R$ 49,99"))
        .andExpect(jsonPath("$.itens[0].possivelDuplicado").value(true));
    consultar("/api/lancamentos-financeiros/faturas?contaId=" + cartao + "&ano=2026&mes=7", usuario)
        .andExpect(jsonPath("$.lancamentos.length()").value(1));
    consultar("/api/lancamentos-financeiros/faturas?contaId=" + cartao + "&ano=2026&mes=9", usuario)
        .andExpect(jsonPath("$.lancamentos.length()").value(0));
  }

  @Test
  void deveReconhecerNaFaturaAParcelaLancadaAntes() throws Exception {
    Sessao usuario = criarUsuario();
    UUID cartao = criarCartao(usuario, "Cartão Inter", 10, 20);
    UUID categoria = criarCategoria(usuario, "Compras", "DESPESA", null);
    LocalDate diaDaCompra = LocalDate.of(2026, 3, 12);
    criarCompraParcelada(usuario, cartao, categoria, "DESPESA", "200.00", diaDaCompra, 4, null)
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.dataVencimento").value("2026-04-20"));

    enviar(
            usuario,
            cartao,
            "fatura-junho.pdf",
            faturaInter(
                "20/06/2026",
                "12 de mar. 2026 LOJA EXEMPLO (Parcela 03 de 04) - R$ 50,00",
                "12 de mar. 2026 OUTRA LOJA (Parcela 01 de 02) - R$ 50,00"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.itens[0].possivelDuplicado").value(true))
        .andExpect(jsonPath("$.itens[1].possivelDuplicado").value(false));
    enviar(
            usuario,
            cartao,
            "fatura-julho.pdf",
            faturaInter("20/07/2026", "12 de mar. 2026 LOJA EXEMPLO (Parcela 04 de 04) - R$ 50,00"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.itens[0].possivelDuplicado").value(true));
    enviar(
            usuario,
            cartao,
            "fatura-agosto.pdf",
            faturaInter("20/08/2026", "12 de mar. 2026 LOJA EXEMPLO (Parcela 04 de 04) - R$ 50,00"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.itens[0].possivelDuplicado").value(false));
  }

  @Test
  void deveImportarAFaturaJaPagaTirandoOValorDaContaDoBanco() throws Exception {
    Sessao usuario = criarUsuario();
    UUID banco =
        idDe(
            postar(
                    usuario,
                    "/api/contas",
                    """
                    {"nome":"Inter","tipo":"CONTA_CORRENTE","saldoInicial":100,
                     "cartao":{"diaFechamento":10,"diaVencimento":20}}
                    """)
                .andExpect(status().isCreated()));
    UUID categoria = criarCategoria(usuario, "Compras", "DESPESA", null);
    byte[] fatura =
        faturaInter(
            "20/06/2026",
            "05 de jun. 2026 PADARIA EXEMPLO - R$ 30,00",
            "06 de jun. 2026 MERCADO EXEMPLO - R$ 20,00");
    String json =
        enviar(usuario, banco, "fatura.pdf", fatura).andReturn().getResponse().getContentAsString();
    UUID cartao = UUID.fromString(JsonPath.read(json, "$.contaId"));
    String selecoes =
        "["
            + selecao(JsonPath.read(json, "$.itens[0].identificador"), categoria)
            + ","
            + selecao(JsonPath.read(json, "$.itens[1].identificador"), categoria)
            + "]";

    confirmarComPagamento(usuario, banco, fatura, selecoes, banco, null)
        .andExpect(status().isBadRequest())
        .andExpect(
            jsonPath("$.message")
                .value("Para marcar a fatura como paga, informe a conta e a data."));
    mockMvc
        .perform(
            multipart("/api/importacoes/confirmar")
                .file(arquivo(documento(transacao("001", "-15"))))
                .param("contaId", banco.toString())
                .param("selecoes", "[]")
                .param("contaPagamentoId", banco.toString())
                .param("dataPagamento", "2026-06-15")
                .header(HttpHeaders.AUTHORIZATION, usuario.bearer()))
        .andExpect(status().isBadRequest())
        .andExpect(
            jsonPath("$.message").value("Só a fatura do cartão pode ser marcada como paga."));
    assertThat(saldoAtual(banco, usuario)).isEqualByComparingTo("100");

    confirmarComPagamento(usuario, banco, fatura, selecoes, banco, "2026-06-10")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.importados").value(2))
        .andExpect(jsonPath("$.faturaPaga").value(50.0));

    assertThat(saldoAtual(banco, usuario)).isEqualByComparingTo("50");
    assertThat(saldoAtual(cartao, usuario)).isEqualByComparingTo("0");
    consultar("/api/lancamentos-financeiros/faturas?contaId=" + cartao + "&ano=2026&mes=6", usuario)
        .andExpect(jsonPath("$.lancamentos[0].status").value("PAGO"))
        .andExpect(jsonPath("$.lancamentos[1].status").value("PAGO"))
        .andExpect(jsonPath("$.lancamentos[0].dataPagamento").value("2026-06-10"));

    revisar(usuario, banco, documento(transacao("002", "-50.00") + transacao("003", "-50.00")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.itens[0].possivelDuplicado").value(true))
        .andExpect(jsonPath("$.itens[1].possivelDuplicado").value(false));
  }

  @Test
  void deveLevarFaturaAoCartaoLigadoEExtratoAContaQuePagaOCartao() throws Exception {
    Sessao usuario = criarUsuario();
    UUID banco =
        idDe(
            postar(
                    usuario,
                    "/api/contas",
                    """
                    {"nome":"Inter","tipo":"CONTA_CORRENTE","saldoInicial":100,
                     "cartao":{"diaFechamento":10,"diaVencimento":20}}
                    """)
                .andExpect(status().isCreated()));
    String cartoes =
        consultar("/api/contas?tipoConta=CARTAO_CREDITO", usuario)
            .andReturn()
            .getResponse()
            .getContentAsString();
    UUID cartao = UUID.fromString(JsonPath.read(cartoes, "$.content[0].id"));
    UUID categoria = criarCategoria(usuario, "Compras", "DESPESA", null);
    byte[] fatura = faturaInter("20/06/2026", "05 de jun. 2026 PADARIA EXEMPLO - R$ 30,00");

    String json =
        enviar(usuario, banco, "fatura.pdf", fatura)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.contaId").value(cartao.toString()))
            .andExpect(jsonPath("$.nomeConta").value("Cartão Inter"))
            .andReturn()
            .getResponse()
            .getContentAsString();
    String compra = JsonPath.read(json, "$.itens[0].identificador");
    confirmarArquivo(usuario, banco, fatura, "[" + selecao(compra, categoria) + "]")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.importados").value(1));
    consultar("/api/lancamentos-financeiros/faturas?contaId=" + cartao + "&ano=2026&mes=6", usuario)
        .andExpect(jsonPath("$.total").value(30.0));
    assertThat(saldoAtual(banco, usuario)).isEqualByComparingTo("100");

    String extrato = documento(transacao("001", "-15"));
    revisar(usuario, cartao, extrato)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.contaId").value(banco.toString()))
        .andExpect(jsonPath("$.nomeConta").value("Inter"));
    confirmar(
            usuario,
            cartao,
            extrato,
            "[" + selecao(identificador(usuario, cartao, extrato, 0), categoria) + "]")
        .andExpect(status().isOk());
    assertThat(saldoAtual(banco, usuario)).isEqualByComparingTo("85");
  }

  @Test
  void deveImportarFaturaDoSantanderNoCartaoComAsParcelasSeguintes() throws Exception {
    Sessao usuario = criarUsuario();
    UUID cartao = criarCartao(usuario, "Cartão Santander", 10, 20);
    UUID categoria = criarCategoria(usuario, "Compras", "DESPESA", null);
    byte[] fatura =
        PdfDeTeste.pdf(
            "Esta é a fatura do seu cartão SANTANDER",
            "realizados até 10/06.",
            "Vencimento",
            "20/06/2026",
            "Detalhamento da Fatura",
            "FULANO DE TAL - 5155 XXXX XXXX 2461",
            "Compra Data Descrição Parcela R$ US$",
            "15/05 PAGAMENTO DE FATURA-INTERNET -500,00",
            "2 15/03 LOJA EXEMPLO 04/05 50,00",
            "05/06 MERCADO EXEMPLO 30,00",
            "VALOR TOTAL 80,00 0,00",
            "Resumo da Fatura");

    String json =
        enviar(usuario, cartao, "fatura.pdf", fatura)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.banco").value("Santander"))
            .andExpect(jsonPath("$.vencimentoDaFatura").value("2026-06-20"))
            .andExpect(jsonPath("$.itens.length()").value(3))
            .andExpect(jsonPath("$.itens[0].importavel").value(false))
            .andExpect(jsonPath("$.itens[1].data").value("2026-03-15"))
            .andExpect(jsonPath("$.itens[1].descricao").value("LOJA EXEMPLO (Parcela 04 de 05)"))
            .andReturn()
            .getResponse()
            .getContentAsString();
    String parcela = JsonPath.read(json, "$.itens[1].identificador");
    String mercado = JsonPath.read(json, "$.itens[2].identificador");

    confirmarArquivo(
            usuario,
            cartao,
            fatura,
            "[" + selecao(parcela, categoria) + "," + selecao(mercado, categoria) + "]")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.importados").value(2))
        .andExpect(jsonPath("$.parcelasFuturas").value(1));
  }

  private static byte[] faturaInter(String vencimento, String... movimentos) {
    List<String> linhas = new ArrayList<>();
    linhas.add("Despesas da fatura");
    linhas.add("CARTÃO 1234****5678");
    linhas.add("Data Movimentação Beneficiário Valor");
    linhas.addAll(List.of(movimentos));
    linhas.add("1234****5678 " + vencimento + " R$ 1.095,90");
    linhas.add("Pontos Loop");
    return PdfDeTeste.pdf(linhas.toArray(String[]::new));
  }

  private ResultActions confirmarArquivo(
      Sessao usuario, UUID conta, byte[] conteudo, String selecoes) throws Exception {
    return mockMvc.perform(
        multipart("/api/importacoes/confirmar")
            .file(new MockMultipartFile("arquivo", "fatura.pdf", "application/pdf", conteudo))
            .param("contaId", conta.toString())
            .param("selecoes", selecoes)
            .header(HttpHeaders.AUTHORIZATION, usuario.bearer()));
  }

  private String identificador(Sessao usuario, UUID conta, String arquivo, int indice)
      throws Exception {
    String json =
        revisar(usuario, conta, arquivo)
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return JsonPath.read(json, "$.itens[" + indice + "].identificador");
  }

  private String selecao(String identificador, UUID categoria) {
    return "{\"identificador\":\"" + identificador + "\",\"categoriaId\":\"" + categoria + "\"}";
  }

  private ResultActions revisar(Sessao usuario, UUID conta, String arquivo) throws Exception {
    return mockMvc.perform(
        multipart("/api/importacoes/revisar")
            .file(arquivo(arquivo))
            .param("contaId", conta.toString())
            .header(HttpHeaders.AUTHORIZATION, usuario.bearer()));
  }

  private ResultActions confirmarComPagamento(
      Sessao usuario,
      UUID conta,
      byte[] conteudo,
      String selecoes,
      UUID contaPagamento,
      String dataPagamento)
      throws Exception {
    MockMultipartHttpServletRequestBuilder pedido =
        multipart("/api/importacoes/confirmar")
            .file(new MockMultipartFile("arquivo", "fatura.pdf", "application/pdf", conteudo));
    pedido
        .param("contaId", conta.toString())
        .param("selecoes", selecoes)
        .param("contaPagamentoId", contaPagamento.toString());
    if (dataPagamento != null) {
      pedido.param("dataPagamento", dataPagamento);
    }
    return mockMvc.perform(pedido.header(HttpHeaders.AUTHORIZATION, usuario.bearer()));
  }

  private ResultActions confirmar(Sessao usuario, UUID conta, String arquivo, String selecoes)
      throws Exception {
    return mockMvc.perform(
        multipart("/api/importacoes/confirmar")
            .file(arquivo(arquivo))
            .param("contaId", conta.toString())
            .param("selecoes", selecoes)
            .header(HttpHeaders.AUTHORIZATION, usuario.bearer()));
  }

  private ResultActions enviar(Sessao usuario, UUID conta, String nome, byte[] conteudo)
      throws Exception {
    return mockMvc.perform(
        multipart("/api/importacoes/revisar")
            .file(new MockMultipartFile("arquivo", nome, "application/octet-stream", conteudo))
            .param("contaId", conta.toString())
            .header(HttpHeaders.AUTHORIZATION, usuario.bearer()));
  }

  private MockMultipartFile arquivo(String texto) {
    return new MockMultipartFile(
        "arquivo", "extrato.ofx", "application/x-ofx", texto.getBytes(StandardCharsets.UTF_8));
  }
}
