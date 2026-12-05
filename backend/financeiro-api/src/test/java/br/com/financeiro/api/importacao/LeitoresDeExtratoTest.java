package br.com.financeiro.api.importacao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import br.com.financeiro.api.common.exception.BusinessException;
import br.com.financeiro.api.importacao.dto.TransacaoLida;
import br.com.financeiro.api.importacao.service.ConversorDeExtratoService;
import br.com.financeiro.api.importacao.service.LeitorCsvInterService;
import br.com.financeiro.api.importacao.service.LeitorCsvSantanderService;
import br.com.financeiro.api.importacao.service.LeitorPdfFaturaInterService;
import br.com.financeiro.api.importacao.service.LeitorPdfFaturaNubankService;
import br.com.financeiro.api.importacao.service.LeitorPdfFaturaSantanderService;
import br.com.financeiro.api.importacao.service.LeitorPdfInterService;
import br.com.financeiro.api.importacao.service.LeitorPdfItauService;
import br.com.financeiro.api.importacao.service.LeitorPdfSantanderService;
import br.com.financeiro.api.importacao.service.TabelaDeExtratoService;
import br.com.financeiro.api.lancamentofinanceiro.enums.TipoLancamentoFinanceiro;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class LeitoresDeExtratoTest {
  private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
  private static final TipoLancamentoFinanceiro RECEITA = TipoLancamentoFinanceiro.RECEITA;
  private static final TipoLancamentoFinanceiro DESPESA = TipoLancamentoFinanceiro.DESPESA;

  private final ConversorDeExtratoService conversor =
      new ConversorDeExtratoService(
          Clock.fixed(LocalDate.of(2026, 6, 15).atStartOfDay(FUSO).toInstant(), FUSO));
  private final TabelaDeExtratoService tabela = new TabelaDeExtratoService(conversor);
  private final LeitorPdfItauService itau = new LeitorPdfItauService(conversor);
  private final LeitorPdfSantanderService santanderPdf = new LeitorPdfSantanderService(conversor);
  private final LeitorPdfInterService interPdf = new LeitorPdfInterService(conversor);
  private final LeitorPdfFaturaInterService faturaInter =
      new LeitorPdfFaturaInterService(conversor);
  private final LeitorPdfFaturaSantanderService faturaSantander =
      new LeitorPdfFaturaSantanderService(conversor);
  private final LeitorPdfFaturaNubankService faturaNubank =
      new LeitorPdfFaturaNubankService(conversor);
  private final LeitorCsvSantanderService santanderCsv = new LeitorCsvSantanderService(tabela);
  private final LeitorCsvInterService interCsv = new LeitorCsvInterService(tabela);

  @Test
  void converteValoresEDatasNosFormatosDosBancos() {
    assertThat(conversor.valor("-R$ 5.069,68")).isEqualByComparingTo("-5069.68");
    assertThat(conversor.valor("R$ 800,00")).isEqualByComparingTo("800");
    assertThat(conversor.valor("R$ -12,30")).isEqualByComparingTo("-12.30");
    assertThat(conversor.valor("1.821,47")).isEqualByComparingTo("1821.47");
    assertThat(conversor.valor("-0,01")).isEqualByComparingTo("-0.01");
    assertThatThrownBy(() -> conversor.valor("12.34")).isInstanceOf(BusinessException.class);
    assertThatThrownBy(() -> conversor.valor("--R$ 1,00")).isInstanceOf(BusinessException.class);
    assertThat(conversor.data("29/02/2028")).isEqualTo(LocalDate.of(2028, 2, 29));
    assertThatThrownBy(() -> conversor.data("30/02/2026"))
        .isInstanceOf(BusinessException.class)
        .hasMessageContaining("data inválida");
    assertThatThrownBy(() -> conversor.data("10/06/1999"))
        .isInstanceOf(BusinessException.class)
        .hasMessageContaining("período");
    assertThat(conversor.ehSaldo("SALDO ANTERIOR")).isTrue();
    assertThat(conversor.ehSaldo("Saldo")).isTrue();
    assertThat(conversor.ehSaldo("Saldão da loja")).isFalse();
  }

  @Test
  void marcaDataFuturaEValorZeroComoNaoImportaveis() {
    TransacaoLida futura =
        conversor.transacao(LocalDate.of(2026, 6, 16), "  Boleto   futuro ", new BigDecimal("-1"));
    assertThat(futura.descricao()).isEqualTo("Boleto futuro");
    assertThat(futura.importavel()).isFalse();
    assertThat(futura.motivo()).contains("Data futura");
    TransacaoLida zero = conversor.transacao(LocalDate.of(2026, 6, 15), " ", BigDecimal.ZERO);
    assertThat(zero.descricao()).isEqualTo("Movimentação bancária");
    assertThat(zero.motivo()).contains("valor zero");
    assertThat(conversor.transacao(LocalDate.of(2026, 6, 1), "x".repeat(300), BigDecimal.ONE))
        .extracting(transacao -> transacao.descricao().length(), TransacaoLida::tipo)
        .containsExactly(180, RECEITA);
  }

  @Test
  void leExtratoDoItauIgnorandoFuturosSaldosDoDiaECabecalhosDePagina() {
    List<String> linhas =
        List.of(
            "Cliente Exemplo",
            "Extrato conta corrente",
            "Período de visualização: 01/06/2026 até 15/06/2026",
            "Lançamentos futuros",
            "Saídas futuras",
            "Data Lançamentos Descrição Valor (R$) Saldo (R$)",
            "30/06/2026 SAÍDA FINANCIAMENTO EXEMPLO -900,00",
            "Lançamentos",
            "Data Lançamentos Descrição Valor (R$) Saldo (R$)",
            "12/06/2026 1.250,10",
            "12/06/2026 PAGAMENTO DE BOLETO CONDOMINIO EXEMPLO -831,64",
            "ADMINISTRADORA",
            "12/06/2026 PAGAMENTO DE PIX QR PADARIA EXEMPLO -37,45",
            "CODE",
            "Data Lançamentos Descrição Valor (R$) Saldo (R$)",
            "11/06/2026 PAGAMENTO DE PIX QR FULANA DE -30,00",
            "CODE TAL SOUZA",
            "11/06/2026 RENDIMENTOS REND PAGO APLIC AUT 0,06",
            "MAIS",
            "10/06/2026 PIX RECEBIDO EMPRESA EXEMPLO 1.821,47",
            "01/06/2026 SALDO ANTERIOR 900,00",
            "Posição consolidada",
            "saldo disponível R$ 1,00",
            "Consulte itau.com.br");
    assertThat(itau.reconhece(linhas)).isTrue();
    assertThat(itau.banco()).isEqualTo("Itaú");
    assertThat(itau.ler(linhas))
        .extracting(
            TransacaoLida::data,
            TransacaoLida::descricao,
            TransacaoLida::valor,
            TransacaoLida::tipo)
        .containsExactly(
            tuple(
                LocalDate.of(2026, 6, 12),
                "PAGAMENTO DE BOLETO CONDOMINIO EXEMPLO ADMINISTRADORA",
                new BigDecimal("831.64"),
                DESPESA),
            tuple(
                LocalDate.of(2026, 6, 12),
                "PAGAMENTO DE PIX QR CODE PADARIA EXEMPLO",
                new BigDecimal("37.45"),
                DESPESA),
            tuple(
                LocalDate.of(2026, 6, 11),
                "PAGAMENTO DE PIX QR CODE FULANA DE TAL SOUZA",
                new BigDecimal("30.00"),
                DESPESA),
            tuple(
                LocalDate.of(2026, 6, 11),
                "RENDIMENTOS REND PAGO APLIC AUT MAIS",
                new BigDecimal("0.06"),
                RECEITA),
            tuple(
                LocalDate.of(2026, 6, 10),
                "PIX RECEBIDO EMPRESA EXEMPLO",
                new BigDecimal("1821.47"),
                RECEITA));
  }

  @Test
  void naoConfundeOutrosPdfsComOExtratoDoItau() {
    assertThat(itau.reconhece(List.of("Extrato conta corrente", "Banco Exemplo"))).isFalse();
    assertThat(itau.reconhece(List.of("Extrato conta corrente", "itau.com.br"))).isFalse();
    assertThat(itau.ler(List.of("10/06/2026 PIX ENVIADO SEM SECAO -1,00"))).isEmpty();
  }

  @Test
  void leExtratoDoSantanderComTipoAcimaEDetalheAbaixoDaData() {
    List<String> linhas =
        List.of(
            "EXTRATO DE CONTA",
            "Agência: 0001 | Conta: 01.000000.0",
            "Saldo inicial Entradas Saídas Saldo final",
            "R$ 100,00 R$ 900,00 R$ 150,00 R$ 850,00",
            "DETALHE DOS MOVIMENTOS",
            "Data Descrição Valor Saldo",
            "Segunda, 15 de junho de 2026",
            "Pix recebido",
            "15/06/2026 R$ 800,00 R$ 850,00",
            "Fulano De Tal",
            "Sexta, 12 de junho de 2026",
            "12/06/2026 Remuneracao aplicacao automatica R$ 0,03 R$ 50,00",
            "Compra cartao deb mc",
            "12/06/2026 -R$ 100,00 R$ 49,97",
            "1/2",
            "DETALHE DOS MOVIMENTOS",
            "Data Descrição Valor Saldo",
            "Mercado Exemplo",
            "Filial Centro",
            "Pix enviado",
            "11/06/2026 -R$ 50,03 R$ 149,97",
            "Loja Exemplo Ltda",
            "11/06/2026 Saldo anterior R$ 200,00 R$ 200,00",
            "2/2");
    assertThat(santanderPdf.reconhece(linhas)).isTrue();
    assertThat(santanderPdf.banco()).isEqualTo("Santander");
    assertThat(santanderPdf.ler(linhas))
        .extracting(TransacaoLida::data, TransacaoLida::descricao, TransacaoLida::valor)
        .containsExactly(
            tuple(
                LocalDate.of(2026, 6, 15),
                "Pix recebido - Fulano De Tal",
                new BigDecimal("800.00")),
            tuple(
                LocalDate.of(2026, 6, 12),
                "Remuneracao aplicacao automatica",
                new BigDecimal("0.03")),
            tuple(
                LocalDate.of(2026, 6, 12),
                "Compra cartao deb mc - Mercado Exemplo Filial Centro",
                new BigDecimal("100.00")),
            tuple(
                LocalDate.of(2026, 6, 11),
                "Pix enviado - Loja Exemplo Ltda",
                new BigDecimal("50.03")));
    assertThat(santanderPdf.reconhece(List.of("EXTRATO DE CONTA", "Data Descrição Valor Saldo")))
        .isFalse();
  }

  @Test
  void leCsvDoSantanderAPartirDoCabecalho() {
    List<List<String>> linhas =
        List.of(
            List.of("Extrato de conta corrente"),
            List.of("Cliente", "Cliente Exemplo"),
            List.of("Lançamentos:"),
            List.of("Data", "Descrição", "Detalhe", "Valor", "Saldo"),
            List.of("15/06/2026", "Pix recebido", "Fulano De Tal", "R$ 800,00", "R$ 850,00"),
            List.of("12/06/2026", "Remuneracao aplicacao automatica", "", "R$ 0,03", "R$ 50,00"),
            List.of(""),
            List.of("12/06/2026", "Compra cartao deb mc", "11/06 Mercado", "-R$ 1.100,00", "R$ 0"),
            List.of("Total", "", "", "R$ 0,00", ""));
    assertThat(santanderCsv.reconhece(linhas)).isTrue();
    assertThat(santanderCsv.banco()).isEqualTo("Santander");
    assertThat(santanderCsv.ler(linhas))
        .extracting(TransacaoLida::descricao, TransacaoLida::valor, TransacaoLida::tipo)
        .containsExactly(
            tuple("Pix recebido - Fulano De Tal", new BigDecimal("800.00"), RECEITA),
            tuple("Remuneracao aplicacao automatica", new BigDecimal("0.03"), RECEITA),
            tuple("Compra cartao deb mc - 11/06 Mercado", new BigDecimal("1100.00"), DESPESA));
    assertThat(santanderCsv.reconhece(List.of(List.of("Data", "Descrição", "Valor")))).isFalse();
    assertThatThrownBy(
            () ->
                santanderCsv.ler(
                    List.of(
                        List.of("Data", "Descrição", "Detalhe", "Valor", "Saldo"),
                        List.of("15/06/2026", "Pix", "Fulano"))))
        .isInstanceOf(BusinessException.class)
        .hasMessageContaining("incompleta");
  }

  @Test
  void leCsvDoInter() {
    List<List<String>> linhas =
        List.of(
            List.of(" Extrato Conta Corrente "),
            List.of("Conta ", "00000000"),
            List.of("Data Lançamento", "Histórico", "Descrição", "Valor", "Saldo"),
            List.of("10/06/2026", "Pix enviado ", "Fulano De Tal", "-12,00", "21,00"),
            List.of("09/06/2026", "Compra no débito", "Padaria    Exemplo   Bra", "-4,50", "33,00"),
            List.of("08/06/2026", "Estorno", "", "1.000,00", "37,50"));
    assertThat(interCsv.reconhece(linhas)).isTrue();
    assertThat(interCsv.banco()).isEqualTo("Inter");
    assertThat(interCsv.ler(linhas))
        .extracting(TransacaoLida::descricao, TransacaoLida::valor, TransacaoLida::tipo)
        .containsExactly(
            tuple("Pix enviado - Fulano De Tal", new BigDecimal("12.00"), DESPESA),
            tuple("Compra no débito - Padaria Exemplo Bra", new BigDecimal("4.50"), DESPESA),
            tuple("Estorno", new BigDecimal("1000.00"), RECEITA));
    assertThat(santanderCsv.reconhece(linhas)).isFalse();
  }

  @Test
  void leExtratoDoInterAgrupadoPorDia() {
    List<String> linhas =
        Arrays.asList(
            "Instituição: Banco Inter,",
            "Saldo total Saldo disponível: Saldo bloqueado:",
            "R$ 21,00 R$ 21,00 R$ 0,00",
            "9 de Junho de 2026 Saldo do dia: R$ 95,00 Valor Saldo por transação",
            "Pix enviado: \"Fulano De Tal\" -R$ 100,00 R$ 100,00",
            "Compra no debito: \"No estabelecimento PADARIA\" -R$ 5,00 R$ 95,00",
            "10 de Março de 2026 Saldo do dia: R$ 1.095,00",
            "Fale com a gente",
            "Pix recebido: \"Empresa Exemplo\" R$ 1.000,00 R$ 1.095,00");
    assertThat(interPdf.reconhece(linhas)).isTrue();
    assertThat(interPdf.banco()).isEqualTo("Inter");
    assertThat(interPdf.ler(linhas))
        .extracting(TransacaoLida::data, TransacaoLida::descricao, TransacaoLida::tipo)
        .containsExactly(
            tuple(LocalDate.of(2026, 6, 9), "Pix enviado: \"Fulano De Tal\"", DESPESA),
            tuple(
                LocalDate.of(2026, 6, 9),
                "Compra no debito: \"No estabelecimento PADARIA\"",
                DESPESA),
            tuple(LocalDate.of(2026, 3, 10), "Pix recebido: \"Empresa Exemplo\"", RECEITA));
    assertThat(interPdf.reconhece(List.of("Banco Exemplo"))).isFalse();
    assertThatThrownBy(() -> interPdf.ler(List.of("9 de Brumário de 2026 Saldo do dia: R$ 1,00")))
        .isInstanceOf(BusinessException.class);
  }

  @Test
  void leFaturaDoCartaoInterComParcelasPagamentoECreditos() {
    List<String> linhas =
        List.of(
            "Resumo da fatura",
            "Data de Vencimento",
            "Este é o valor que você precisa pagar nesse mês 20/06/2026",
            "Parcelamento Total Parcelamento Total",
            "1 + 2 de R$ 1.310,22 R$ 3.930,66 1 + 8 de R$ 567,03 R$ 5.103,27",
            "Despesas da fatura",
            "CARTÃO 1234****5678",
            "Data Movimentação Beneficiário Valor",
            "03 de jun. 2026 PAGAMENTO ON LINE - + R$ 2.368,32",
            "12 de mar. 2026 LOJA EXEMPLO (Parcela 04 de 04) - R$ 54,66",
            "Total CARTÃO 1234****5678 R$ 54,66",
            "CARTÃO 8765****4321",
            "05 de jun. 2026 OPENAI *ASSINATURA - R$ 1.114,69",
            "Valor e símbolo da moeda de origem: 20,00 USD",
            "Cotação do dólar americano: R$ 5,7347",
            "07 de jun. 2026 IOF INTERNACIONAL - R$ 4,01",
            "08 de jun. 2026 ESTORNO LOJA EXEMPLO - + R$ 10,00",
            "09 de jun. 2026 PADARIA EXEMPLO FULANO DE TAL R$ 12,00",
            "FULANO DE TAL",
            "1234****5678 20/06/2026 R$ 1.193,03",
            "Próxima fatura",
            "LOJA EXEMPLO (Parcela 02 de 04) R$ 195,00",
            "Fale com a gente pelo chat, no nosso Super App, ou acesse: www.bancointer.com.br");
    assertThat(faturaInter.reconhece(linhas)).isTrue();
    assertThat(faturaInter.banco()).isEqualTo("Inter");
    assertThat(faturaInter.vencimentoDaFatura(linhas)).isEqualTo(LocalDate.of(2026, 6, 20));
    assertThat(faturaInter.ler(linhas))
        .extracting(
            TransacaoLida::data,
            TransacaoLida::descricao,
            TransacaoLida::valor,
            TransacaoLida::tipo,
            TransacaoLida::importavel)
        .containsExactly(
            tuple(
                LocalDate.of(2026, 6, 3),
                "PAGAMENTO ON LINE",
                new BigDecimal("2368.32"),
                RECEITA,
                false),
            tuple(
                LocalDate.of(2026, 3, 12),
                "LOJA EXEMPLO (Parcela 04 de 04)",
                new BigDecimal("54.66"),
                DESPESA,
                true),
            tuple(
                LocalDate.of(2026, 6, 5),
                "OPENAI *ASSINATURA",
                new BigDecimal("1114.69"),
                DESPESA,
                true),
            tuple(
                LocalDate.of(2026, 6, 7),
                "IOF INTERNACIONAL",
                new BigDecimal("4.01"),
                DESPESA,
                true),
            tuple(
                LocalDate.of(2026, 6, 8),
                "ESTORNO LOJA EXEMPLO",
                new BigDecimal("10.00"),
                RECEITA,
                false),
            tuple(
                LocalDate.of(2026, 6, 9),
                "PADARIA EXEMPLO FULANO DE TAL",
                new BigDecimal("12.00"),
                DESPESA,
                true));
    assertThat(faturaInter.ler(linhas))
        .extracting(TransacaoLida::motivo)
        .containsExactly(
            "Pagamento da fatura anterior: registre pelo Pagar fatura.",
            null,
            null,
            null,
            "Crédito na fatura: revise e registre manualmente.",
            null);
  }

  @Test
  void naoConfundeFaturaDoInterComExtratosDeConta() {
    List<String> fatura =
        List.of("Despesas da fatura", "1234****5678 20/06/2026 R$ 1,00", "Pontos Loop");
    assertThat(faturaInter.reconhece(fatura)).isTrue();
    assertThat(interPdf.reconhece(fatura)).isFalse();
    assertThat(itau.reconhece(fatura)).isFalse();
    assertThat(santanderPdf.reconhece(fatura)).isFalse();
    assertThat(faturaInter.reconhece(List.of("Despesas da fatura", "Banco Exemplo"))).isFalse();
    assertThat(
            faturaInter.reconhece(
                List.of("Instituição: Banco Inter", "www.bancointer.com.br", "Saldo do dia")))
        .isFalse();
    assertThat(interPdf.vencimentoDaFatura(List.of("Instituição: Banco Inter"))).isNull();
    assertThatThrownBy(() -> faturaInter.vencimentoDaFatura(List.of("Despesas da fatura")))
        .isInstanceOf(BusinessException.class)
        .hasMessageContaining("vencimento");
    assertThatThrownBy(() -> faturaInter.ler(List.of("03 de xyz. 2026 LOJA - R$ 1,00")))
        .isInstanceOf(BusinessException.class)
        .hasMessageContaining("data inválida");
  }

  @Test
  void leFaturaDoCartaoSantanderComParcelasDoAnoAnteriorECreditos() {
    List<String> linhas =
        List.of(
            "Olá, Fulano! Esta é a fatura do seu cartão SANTANDER",
            "realizados até 09/06.",
            "Total a Pagar",
            "R$ 1.234,56",
            "Vencimento",
            "16/06/2026",
            "Detalhamento da Fatura",
            "FULANO DE TAL - 5155 XXXX XXXX 2461",
            "Pagamento e Demais Créditos",
            "Compra Data Descrição Parcela R$ US$",
            "15/05 PAGAMENTO DE FATURA-INTERNET -4.754,87",
            "20/05 ESTORNO LOJA EXEMPLO -10,00",
            "Parcelamentos",
            "Compra Data Descrição Parcela R$ US$",
            "2 15/10 AZULVIA*LTHQWF4000FD9 08/10 962,33",
            "10/06 PG *DIETAAI ASSINATURA 12/12 19,90",
            "01/03 LOJA EXEMPLO 14/18 50,00",
            "Despesas",
            "Compra Data Descrição Parcela R$ US$",
            "3 24/05 DROGASIL 3177 31,48",
            "02/06 COMPRA NO EXTERIOR 100,00 18,00",
            "09/06 ANUIDADE DIFERENCIADA 07/12 0,00",
            "VALOR TOTAL 1.000,00 0,00",
            "@ FULANO DE TAL - 5428 XXXX XXXX 1120",
            "Despesas",
            "02/06 GOOGLE ONE 14,99",
            "VALOR TOTAL 14,99 0,00",
            "Resumo da Fatura",
            "Saldo Anterior 4.754,87",
            "01/06 FORA DO DETALHAMENTO 1,00");
    assertThat(faturaSantander.reconhece(linhas)).isTrue();
    assertThat(faturaSantander.banco()).isEqualTo("Santander");
    assertThat(faturaSantander.leNaOrdemDoArquivo()).isTrue();
    assertThat(faturaSantander.vencimentoDaFatura(linhas)).isEqualTo(LocalDate.of(2026, 6, 16));
    assertThat(faturaSantander.ler(linhas))
        .extracting(
            TransacaoLida::data,
            TransacaoLida::descricao,
            TransacaoLida::valor,
            TransacaoLida::tipo,
            TransacaoLida::motivo)
        .containsExactly(
            tuple(
                LocalDate.of(2026, 5, 15),
                "PAGAMENTO DE FATURA-INTERNET",
                new BigDecimal("4754.87"),
                RECEITA,
                "Pagamento da fatura anterior: registre pelo Pagar fatura."),
            tuple(
                LocalDate.of(2026, 5, 20),
                "ESTORNO LOJA EXEMPLO",
                new BigDecimal("10.00"),
                RECEITA,
                "Crédito na fatura: revise e registre manualmente."),
            tuple(
                LocalDate.of(2025, 10, 15),
                "AZULVIA*LTHQWF4000FD9 (Parcela 08 de 10)",
                new BigDecimal("962.33"),
                DESPESA,
                null),
            tuple(
                LocalDate.of(2025, 6, 10),
                "PG *DIETAAI ASSINATURA (Parcela 12 de 12)",
                new BigDecimal("19.90"),
                DESPESA,
                null),
            tuple(
                LocalDate.of(2025, 3, 1),
                "LOJA EXEMPLO (Parcela 14 de 18)",
                new BigDecimal("50.00"),
                DESPESA,
                null),
            tuple(
                LocalDate.of(2026, 5, 24), "DROGASIL 3177", new BigDecimal("31.48"), DESPESA, null),
            tuple(
                LocalDate.of(2026, 6, 2),
                "COMPRA NO EXTERIOR",
                new BigDecimal("100.00"),
                DESPESA,
                null),
            tuple(
                LocalDate.of(2026, 6, 9),
                "ANUIDADE DIFERENCIADA (Parcela 07 de 12)",
                new BigDecimal("0.00"),
                RECEITA,
                "Transações com valor zero não são importadas."),
            tuple(LocalDate.of(2026, 6, 2), "GOOGLE ONE", new BigDecimal("14.99"), DESPESA, null));
  }

  @Test
  void naoConfundeFaturaDoSantanderComExtratosDeConta() {
    List<String> fatura =
        List.of("Detalhamento da Fatura", "WWW.SANTANDER.COM.BR/CARTOES", "Vencimento");
    assertThat(faturaSantander.reconhece(fatura)).isTrue();
    assertThat(santanderPdf.reconhece(fatura)).isFalse();
    assertThat(faturaInter.reconhece(fatura)).isFalse();
    assertThat(itau.reconhece(fatura)).isFalse();
    assertThat(interPdf.reconhece(fatura)).isFalse();
    assertThat(
            faturaSantander.reconhece(
                List.of("Extrato de conta", "Santander", "detalhe dos movimentos")))
        .isFalse();
    assertThat(faturaSantander.reconhece(List.of("Detalhamento da Fatura", "Banco Exemplo")))
        .isFalse();
    assertThatThrownBy(() -> faturaSantander.vencimentoDaFatura(fatura))
        .isInstanceOf(BusinessException.class)
        .hasMessageContaining("vencimento");
    assertThat(
            faturaSantander.ler(
                List.of(
                    "Vencimento",
                    "16/06/2026",
                    "Detalhamento da Fatura",
                    "16/06 LOJA EXEMPLO 10,00",
                    "17/06 LOJA EXEMPLO 20,00")))
        .extracting(TransacaoLida::data)
        .containsExactly(LocalDate.of(2026, 6, 16), LocalDate.of(2025, 6, 17));
  }

  @Test
  void leFaturaDoCartaoNubankComParcelaPagamentoECredito() {
    List<String> linhas =
        List.of(
            "Olá, Fulano.",
            "Data de vencimento: 10 JUN 2026",
            "Período vigente: 26 ABR a 27 MAI",
            "FATURA 10 JUN 2026 EMISSÃO E ENVIO 03 JUN 2026",
            "Nu Pagamentos S.A. SAC 4020 0182",
            "TRANSAÇÕES DE 04 MAI A 03 JUN",
            "Fulano de Tal R$ 1.623,00",
            "04 MAI •••• 9774 Loja Exemplo - Parcela 4/4 R$ 503,00",
            "20 MAI •••• 9774 Openai *Chatgpt R$ 1.110,59",
            "USD 20,00",
            "Conversão: US$ 1 = R$ 5,55",
            "21 MAI Estorno de \"Loja Exemplo\" −R$ 10,00",
            "31 DEZ •••• 9774 Compra do Ano Passado R$ 9,41",
            "Pagamentos -R$ 503,00",
            "05 MAI Pagamento em 05 MAI −R$ 503,00",
            "Como assegurado pela Resolução CMN nº 5.112 de 21/12/2023, o valor total");
    assertThat(faturaNubank.reconhece(linhas)).isTrue();
    assertThat(faturaNubank.banco()).isEqualTo("Nubank");
    assertThat(faturaNubank.vencimentoDaFatura(linhas)).isEqualTo(LocalDate.of(2026, 6, 10));
    assertThat(faturaNubank.ler(linhas))
        .extracting(
            TransacaoLida::data,
            TransacaoLida::descricao,
            TransacaoLida::valor,
            TransacaoLida::tipo,
            TransacaoLida::motivo)
        .containsExactly(
            tuple(
                LocalDate.of(2026, 5, 4),
                "Loja Exemplo (Parcela 04 de 04)",
                new BigDecimal("503.00"),
                DESPESA,
                null),
            tuple(
                LocalDate.of(2026, 5, 20),
                "Openai *Chatgpt",
                new BigDecimal("1110.59"),
                DESPESA,
                null),
            tuple(
                LocalDate.of(2026, 5, 21),
                "Estorno de \"Loja Exemplo\"",
                new BigDecimal("10.00"),
                RECEITA,
                "Crédito na fatura: revise e registre manualmente."),
            tuple(
                LocalDate.of(2025, 12, 31),
                "Compra do Ano Passado",
                new BigDecimal("9.41"),
                DESPESA,
                null),
            tuple(
                LocalDate.of(2026, 5, 5),
                "Pagamento em 05 MAI",
                new BigDecimal("503.00"),
                RECEITA,
                "Pagamento da fatura anterior: registre pelo Pagar fatura."));
  }

  @Test
  void naoConfundeFaturaDoNubankComOutrosArquivos() {
    List<String> fatura =
        List.of("Data de vencimento: 03 JUN 2026", "Nu Pagamentos S.A.", "TRANSAÇÕES DE 26 ABR");
    assertThat(faturaNubank.reconhece(fatura)).isTrue();
    assertThat(faturaInter.reconhece(fatura)).isFalse();
    assertThat(faturaSantander.reconhece(fatura)).isFalse();
    assertThat(santanderPdf.reconhece(fatura)).isFalse();
    assertThat(itau.reconhece(fatura)).isFalse();
    assertThat(interPdf.reconhece(fatura)).isFalse();
    assertThat(faturaNubank.reconhece(List.of("TRANSAÇÕES DE 26 ABR", "Banco Exemplo"))).isFalse();
    assertThat(faturaNubank.reconhece(List.of("Nubank", "Extrato"))).isFalse();
    assertThatThrownBy(() -> faturaNubank.vencimentoDaFatura(List.of("Nubank")))
        .isInstanceOf(BusinessException.class)
        .hasMessageContaining("vencimento");
    assertThat(
            faturaNubank.ler(
                List.of(
                    "Data de vencimento: 03 JUN 2026",
                    "TRANSAÇÕES DE 26 ABR A 27 MAI",
                    "02 JUN Compra Depois do Vencimento R$ 1,00")))
        .extracting(TransacaoLida::data)
        .containsExactly(LocalDate.of(2026, 6, 2));
    assertThatThrownBy(
            () ->
                faturaNubank.ler(
                    List.of(
                        "Data de vencimento: 03 JUN 2026",
                        "TRANSAÇÕES DE 26 ABR A 27 MAI",
                        "02 XYZ Loja R$ 1,00")))
        .isInstanceOf(BusinessException.class)
        .hasMessageContaining("data inválida");
  }
}
