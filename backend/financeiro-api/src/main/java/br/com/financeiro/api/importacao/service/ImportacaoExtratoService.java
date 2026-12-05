package br.com.financeiro.api.importacao.service;

import br.com.financeiro.api.common.exception.BusinessException;
import br.com.financeiro.api.common.util.NormalizadorTexto;
import br.com.financeiro.api.conta.entity.Conta;
import br.com.financeiro.api.conta.enums.TipoConta;
import br.com.financeiro.api.conta.service.ContaService;
import br.com.financeiro.api.importacao.dto.ConfirmacaoImportacaoResponse;
import br.com.financeiro.api.importacao.dto.ExtratoLido;
import br.com.financeiro.api.importacao.dto.ItemExtratoResponse;
import br.com.financeiro.api.importacao.dto.RevisaoExtratoResponse;
import br.com.financeiro.api.importacao.dto.SelecaoItemExtratoRequest;
import br.com.financeiro.api.importacao.dto.TransacaoLida;
import br.com.financeiro.api.importacao.entity.ItemImportado;
import br.com.financeiro.api.importacao.enums.FormatoExtrato;
import br.com.financeiro.api.importacao.repository.ItemImportadoRepository;
import br.com.financeiro.api.lancamentofinanceiro.dto.CriarLancamentoFinanceiroRequest;
import br.com.financeiro.api.lancamentofinanceiro.dto.LancamentoFinanceiroResponse;
import br.com.financeiro.api.lancamentofinanceiro.dto.PagarFaturaRequest;
import br.com.financeiro.api.lancamentofinanceiro.enums.StatusLancamentoFinanceiro;
import br.com.financeiro.api.lancamentofinanceiro.enums.TipoLancamentoFinanceiro;
import br.com.financeiro.api.lancamentofinanceiro.service.LancamentoFinanceiroService;
import br.com.financeiro.api.transferencia.service.TransferenciaService;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.ObjectMapper;

@Service
@RequiredArgsConstructor
public class ImportacaoExtratoService {
  static final int LIMITE_BYTES = 2 * 1024 * 1024;
  static final int LIMITE_TRANSACOES = 1000;
  private static final int FOLGA_EM_DIAS = 45;
  private static final Pattern PARCELA =
      Pattern.compile("parcela\\s+(\\d{1,2})\\s+de\\s+(\\d{1,2})", Pattern.CASE_INSENSITIVE);
  private static final BigDecimal UM_CENTAVO = new BigDecimal("0.01");

  private final LeitorOfxService leitorOfx;
  private final TextoPdfService textoPdf;
  private final TabelaCsvService tabelaCsv;
  private final ObjectProvider<LeitorDeExtratoPdf> leitoresPdf;
  private final ObjectProvider<LeitorDeExtratoCsv> leitoresCsv;
  private final ContaService contaService;
  private final LancamentoFinanceiroService lancamentoService;
  private final TransferenciaService transferenciaService;
  private final ItemImportadoRepository repository;
  private final ObjectMapper objectMapper;

  @Transactional(readOnly = true)
  public RevisaoExtratoResponse revisar(
      UUID usuarioId, UUID contaEscolhidaId, MultipartFile arquivo) {
    Conta escolhida = contaService.buscarContaAtiva(contaEscolhidaId, usuarioId);
    ExtratoLido extrato = ler(arquivo);
    Conta conta = destino(usuarioId, escolhida, extrato);
    UUID contaId = conta.getId();
    List<TransacaoLida> transacoes = extrato.transacoes();
    Set<String> jaImportados = new HashSet<>();
    Map<String, Integer> semPar = lancamentosDaConta(usuarioId, contaId, extrato);
    for (TransacaoLida transacao : transacoes) {
      Optional<ItemImportado> item =
          repository.findByUsuarioIdAndContaIdAndIdentificador(
              usuarioId, contaId, transacao.identificador());
      if (item.isPresent() && lancamentoAtivo(usuarioId, item.get())) {
        jaImportados.add(transacao.identificador());
        consumirParecido(semPar, "", transacao);
      }
    }
    List<ItemExtratoResponse> itens = new ArrayList<>();
    for (TransacaoLida transacao : transacoes) {
      boolean jaImportado = jaImportados.contains(transacao.identificador());
      boolean possivelDuplicado =
          !jaImportado && transacao.importavel() && consumirParecido(semPar, "", transacao);
      itens.add(
          new ItemExtratoResponse(
              transacao.identificador(),
              transacao.data(),
              transacao.descricao(),
              transacao.valor(),
              transacao.tipo(),
              jaImportado,
              possivelDuplicado,
              transacao.importavel(),
              transacao.motivo()));
    }
    return new RevisaoExtratoResponse(
        extrato.formato(),
        extrato.banco(),
        extrato.vencimentoDaFatura(),
        contaId,
        conta.getNome(),
        itens,
        "BRL");
  }

  @Transactional
  public ConfirmacaoImportacaoResponse confirmar(
      UUID usuarioId,
      UUID contaEscolhidaId,
      MultipartFile arquivo,
      String selecoesJson,
      UUID contaPagamentoId,
      LocalDate dataPagamento) {
    Conta escolhida = contaService.buscarContaAtiva(contaEscolhidaId, usuarioId);
    ExtratoLido extrato = ler(arquivo);
    Conta conta = destino(usuarioId, escolhida, extrato);
    UUID contaId = conta.getId();
    validarPagamento(extrato, contaPagamentoId, dataPagamento);
    List<SelecaoItemExtratoRequest> selecoes = selecoes(selecoesJson);
    Map<String, TransacaoLida> porId =
        extrato.transacoes().stream()
            .collect(Collectors.toMap(TransacaoLida::identificador, Function.identity()));
    validarSelecoes(selecoes, porId);
    contaService.travar(conta);
    if (!Boolean.TRUE.equals(conta.getAtiva())) {
      throw new BusinessException("A conta informada está inativa.");
    }
    validarTipo(conta, extrato);
    int importados = 0;
    int parcelasFuturas = 0;
    for (SelecaoItemExtratoRequest selecao : selecoes) {
      TransacaoLida transacao = porId.get(selecao.identificador());
      Optional<ItemImportado> anterior =
          repository.findByUsuarioIdAndContaIdAndIdentificador(
              usuarioId, contaId, transacao.identificador());
      if (anterior.isPresent() && lancamentoAtivo(usuarioId, anterior.get())) {
        continue;
      }
      LancamentoFinanceiroResponse lancamento =
          lancar(usuarioId, contaId, extrato, transacao, selecao);
      ItemImportado item =
          anterior.orElseGet(
              () ->
                  ItemImportado.builder()
                      .usuarioId(usuarioId)
                      .contaId(contaId)
                      .identificador(transacao.identificador())
                      .build());
      item.setFormato(extrato.formato());
      item.setLancamentoId(lancamento.id());
      repository.saveAndFlush(item);
      importados++;
      if (extrato.ehFatura()) {
        parcelasFuturas +=
            lancarParcelasSeguintes(usuarioId, contaId, extrato, transacao, selecao.categoriaId());
      }
    }
    BigDecimal faturaPaga =
        contaPagamentoId == null
            ? null
            : pagarFatura(usuarioId, contaId, extrato, contaPagamentoId, dataPagamento);
    return new ConfirmacaoImportacaoResponse(
        importados, extrato.transacoes().size() - importados, parcelasFuturas, faturaPaga);
  }

  private static void validarSelecoes(
      List<SelecaoItemExtratoRequest> selecoes, Map<String, TransacaoLida> porId) {
    Set<String> escolhidos = new HashSet<>();
    for (SelecaoItemExtratoRequest selecao : selecoes) {
      if (selecao == null
          || selecao.categoriaId() == null
          || !porId.containsKey(selecao.identificador())
          || !escolhidos.add(selecao.identificador())
          || !porId.get(selecao.identificador()).importavel()) {
        throw new BusinessException(
            "Revise os itens selecionados e informe uma categoria para cada transação importável.");
      }
    }
  }

  private BigDecimal pagarFatura(
      UUID usuarioId,
      UUID cartaoId,
      ExtratoLido extrato,
      UUID contaPagamentoId,
      LocalDate dataPagamento) {
    LocalDate vencimento = extrato.vencimentoDaFatura();
    return lancamentoService
        .pagarFatura(
            usuarioId,
            new PagarFaturaRequest(
                cartaoId,
                vencimento.getYear(),
                vencimento.getMonthValue(),
                contaPagamentoId,
                dataPagamento))
        .total();
  }

  private static void validarPagamento(
      ExtratoLido extrato, UUID contaPagamentoId, LocalDate dataPagamento) {
    if (contaPagamentoId == null && dataPagamento == null) {
      return;
    }
    if (!extrato.ehFatura()) {
      throw new BusinessException("Só a fatura do cartão pode ser marcada como paga.");
    }
    if (contaPagamentoId == null || dataPagamento == null) {
      throw new BusinessException("Para marcar a fatura como paga, informe a conta e a data.");
    }
  }

  private boolean lancamentoAtivo(UUID usuarioId, ItemImportado item) {
    return lancamentoService.buscarPorId(item.getLancamentoId(), usuarioId).status()
        != StatusLancamentoFinanceiro.CANCELADO;
  }

  private int lancarParcelasSeguintes(
      UUID usuarioId,
      UUID contaId,
      ExtratoLido extrato,
      TransacaoLida transacao,
      UUID categoriaId) {
    Matcher parcela = PARCELA.matcher(transacao.descricao());
    if (!parcela.find()) {
      return 0;
    }
    int atual = Integer.parseInt(parcela.group(1));
    int total = Integer.parseInt(parcela.group(2));
    if (atual < 1 || atual >= total) {
      return 0;
    }
    LocalDate vencimento = extrato.vencimentoDaFatura();
    YearMonth primeiroMes = YearMonth.from(vencimento).plusMonths(1);
    YearMonth ultimoMes = YearMonth.from(vencimento).plusMonths((long) total - atual);
    Map<String, Integer> existentes =
        contarLancamentos(
            usuarioId,
            contaId,
            primeiroMes.atDay(1),
            ultimoMes.atEndOfMonth(),
            lancamento -> YearMonth.from(lancamento.dataCompetencia()) + "|" + chave(lancamento));
    int criadas = 0;
    for (int numero = atual + 1; numero <= total; numero++) {
      LocalDate vencimentoDaParcela = vencimento.plusMonths((long) numero - atual);
      if (consumirParecido(existentes, YearMonth.from(vencimentoDaParcela) + "|", transacao)) {
        continue;
      }
      lancamentoService.lancarCompraDaFatura(
          usuarioId,
          new CriarLancamentoFinanceiroRequest(
              contaId,
              categoriaId,
              descricaoDaParcela(transacao.descricao(), parcela, numero),
              transacao.tipo(),
              transacao.valor(),
              transacao.data(),
              null,
              null,
              "Parcela criada pela importação da fatura " + extrato.formato(),
              null),
          vencimentoDaParcela);
      criadas++;
    }
    return criadas;
  }

  private static String descricaoDaParcela(String descricao, Matcher parcela, int numero) {
    String digitos = "%0" + parcela.group(1).length() + "d";
    return descricao.substring(0, parcela.start(1))
        + digitos.formatted(numero)
        + descricao.substring(parcela.end(1));
  }

  private LancamentoFinanceiroResponse lancar(
      UUID usuarioId,
      UUID contaId,
      ExtratoLido extrato,
      TransacaoLida transacao,
      SelecaoItemExtratoRequest selecao) {
    if (extrato.ehFatura()) {
      return lancamentoService.lancarCompraDaFatura(
          usuarioId,
          new CriarLancamentoFinanceiroRequest(
              contaId,
              selecao.categoriaId(),
              transacao.descricao(),
              transacao.tipo(),
              transacao.valor(),
              transacao.data(),
              null,
              null,
              "Importado de fatura " + extrato.formato(),
              null),
          extrato.vencimentoDaFatura());
    }
    return lancamentoService.criar(
        usuarioId,
        new CriarLancamentoFinanceiroRequest(
            contaId,
            selecao.categoriaId(),
            transacao.descricao(),
            transacao.tipo(),
            transacao.valor(),
            transacao.data(),
            transacao.data(),
            transacao.data(),
            "Importado de extrato " + extrato.formato(),
            null));
  }

  private Conta destino(UUID usuarioId, Conta escolhida, ExtratoLido extrato) {
    Conta conta =
        extrato.ehFatura() != escolhida.ehCartaoDeCredito()
            ? contaService.buscarContaLigada(escolhida).orElse(escolhida)
            : escolhida;
    validarDestino(usuarioId, conta, extrato);
    return conta;
  }

  private void validarDestino(UUID usuarioId, Conta conta, ExtratoLido extrato) {
    if (extrato.ehFatura() && conta.getTipo() != TipoConta.CARTAO_CREDITO) {
      boolean temCartao =
          !contaService
              .listar(usuarioId, TipoConta.CARTAO_CREDITO, true, Pageable.ofSize(1))
              .isEmpty();
      throw new BusinessException(
          "Este arquivo é a fatura do cartão %s, e %s não é um cartão. %s"
              .formatted(
                  extrato.banco(),
                  conta.getNome(),
                  temCartao
                      ? "Em Conta de destino, escolha o cartão de crédito, ou ligue o cartão a"
                          + " %s em Contas.".formatted(conta.getNome())
                      : "Cadastre o cartão em Contas: edite a conta do banco e marque que ela"
                          + " tem cartão de crédito."));
    }
    validarTipo(conta, extrato);
  }

  private void validarTipo(Conta conta, ExtratoLido extrato) {
    if (!extrato.ehFatura()
        && conta.getTipo() != TipoConta.CONTA_CORRENTE
        && conta.getTipo() != TipoConta.POUPANCA) {
      throw new BusinessException(
          "Escolha uma conta corrente ou poupança para importar o extrato.");
    }
  }

  private ExtratoLido ler(MultipartFile arquivo) {
    if (arquivo.isEmpty() || arquivo.getSize() > LIMITE_BYTES) {
      throw new BusinessException("Envie um arquivo de extrato com conteúdo e até 2 MB.");
    }
    byte[] conteudo;
    try {
      conteudo = arquivo.getBytes();
    } catch (IOException exception) {
      throw new BusinessException("Não foi possível ler o arquivo. Envie novamente.");
    }
    ExtratoLido extrato =
        switch (formatoDe(arquivo.getOriginalFilename(), conteudo)) {
          case OFX -> new ExtratoLido(FormatoExtrato.OFX, null, leitorOfx.ler(conteudo));
          case PDF -> lerPdf(conteudo);
          case CSV -> lerCsv(conteudo);
        };
    if (extrato.transacoes().isEmpty()) {
      throw new BusinessException("O extrato não tem transações para importar.");
    }
    if (extrato.transacoes().size() > LIMITE_TRANSACOES) {
      throw new BusinessException("O arquivo deve ter no máximo 1.000 transações.");
    }
    return extrato;
  }

  private FormatoExtrato formatoDe(String nomeDoArquivo, byte[] conteudo) {
    String inicio =
        new String(conteudo, 0, Math.min(conteudo.length, 1024), StandardCharsets.ISO_8859_1)
            .toUpperCase(Locale.ROOT);
    String nome = Objects.requireNonNullElse(nomeDoArquivo, "").toLowerCase(Locale.ROOT);
    if (inicio.startsWith("%PDF-")) {
      return FormatoExtrato.PDF;
    }
    if (inicio.contains("OFXHEADER") || inicio.contains("<OFX") || nome.endsWith(".ofx")) {
      return FormatoExtrato.OFX;
    }
    if (nome.endsWith(".csv")) {
      return FormatoExtrato.CSV;
    }
    throw new BusinessException("Formato não reconhecido. Envie o extrato em OFX, CSV ou PDF.");
  }

  private ExtratoLido lerPdf(byte[] conteudo) {
    List<String> linhas = textoPdf.linhas(conteudo);
    LeitorDeExtratoPdf leitor =
        leitoresPdf
            .orderedStream()
            .filter(candidato -> candidato.reconhece(linhas))
            .findFirst()
            .orElseThrow(
                () ->
                    new BusinessException(
                        "Ainda não sabemos ler extratos em PDF deste banco. Se o banco oferecer"
                            + " OFX, use esse formato."));
    List<String> linhasDoLeitor =
        leitor.leNaOrdemDoArquivo() ? textoPdf.linhas(conteudo, false) : linhas;
    return new ExtratoLido(
        FormatoExtrato.PDF,
        leitor.banco(),
        leitor.vencimentoDaFatura(linhasDoLeitor),
        identificar(leitor.banco(), leitor.ler(linhasDoLeitor)));
  }

  private ExtratoLido lerCsv(byte[] conteudo) {
    List<List<String>> linhas = tabelaCsv.linhas(conteudo);
    LeitorDeExtratoCsv leitor =
        leitoresCsv
            .orderedStream()
            .filter(candidato -> candidato.reconhece(linhas))
            .findFirst()
            .orElseThrow(
                () ->
                    new BusinessException(
                        "Ainda não sabemos ler o CSV deste banco. Se o banco oferecer OFX, use"
                            + " esse formato."));
    return new ExtratoLido(
        FormatoExtrato.CSV, leitor.banco(), identificar(leitor.banco(), leitor.ler(linhas)));
  }

  private List<TransacaoLida> identificar(String banco, List<TransacaoLida> transacoes) {
    Map<String, Integer> ocorrencias = new HashMap<>();
    return transacoes.stream()
        .map(
            transacao -> {
              String base =
                  String.join(
                      "\u0000",
                      banco,
                      chave(transacao),
                      NormalizadorTexto.normalizarParaComparacao(transacao.descricao()));
              int ordem = ocorrencias.merge(base, 1, Integer::sum);
              return transacao.comIdentificador(hash(base + "\u0000" + ordem));
            })
        .toList();
  }

  private Map<String, Integer> lancamentosDaConta(
      UUID usuarioId, UUID contaId, ExtratoLido extrato) {
    LocalDate inicio;
    LocalDate fim;
    if (extrato.ehFatura()) {
      YearMonth mesDaFatura = YearMonth.from(extrato.vencimentoDaFatura());
      inicio = mesDaFatura.atDay(1);
      fim = mesDaFatura.atEndOfMonth();
    } else {
      List<TransacaoLida> transacoes = extrato.transacoes();
      inicio =
          transacoes.stream()
              .map(TransacaoLida::data)
              .min(Comparator.naturalOrder())
              .orElseThrow()
              .minusDays(FOLGA_EM_DIAS);
      fim =
          transacoes.stream()
              .map(TransacaoLida::data)
              .max(Comparator.naturalOrder())
              .orElseThrow()
              .plusDays(FOLGA_EM_DIAS);
    }
    Map<String, Integer> contagem = contarLancamentos(usuarioId, contaId, inicio, fim, this::chave);
    if (!extrato.ehFatura()) {
      contarTransferencias(usuarioId, contaId, inicio, fim, contagem);
    }
    return contagem;
  }

  private void contarTransferencias(
      UUID usuarioId,
      UUID contaId,
      LocalDate inicio,
      LocalDate fim,
      Map<String, Integer> contagem) {
    transferenciaService.listar(usuarioId, contaId, inicio, fim, Pageable.unpaged()).stream()
        .filter(transferencia -> !Boolean.TRUE.equals(transferencia.cancelada()))
        .forEach(
            transferencia -> {
              TipoLancamentoFinanceiro tipo =
                  contaId.equals(transferencia.contaOrigemId())
                      ? TipoLancamentoFinanceiro.DESPESA
                      : TipoLancamentoFinanceiro.RECEITA;
              contagem.merge(
                  chave(transferencia.dataTransferencia(), tipo.name(), transferencia.valor()),
                  1,
                  Integer::sum);
            });
  }

  private Map<String, Integer> contarLancamentos(
      UUID usuarioId,
      UUID contaId,
      LocalDate inicio,
      LocalDate fim,
      Function<LancamentoFinanceiroResponse, String> chave) {
    Map<String, Integer> contagem = new HashMap<>();
    lancamentoService
        .listar(usuarioId, null, null, contaId, null, inicio, fim, Pageable.unpaged())
        .stream()
        .filter(lancamento -> lancamento.status() != StatusLancamentoFinanceiro.CANCELADO)
        .forEach(lancamento -> contagem.merge(chave.apply(lancamento), 1, Integer::sum));
    return contagem;
  }

  private boolean consumirParecido(
      Map<String, Integer> contagem, String prefixo, TransacaoLida transacao) {
    if (consumir(contagem, prefixo + chave(transacao))) {
      return true;
    }
    if (!PARCELA.matcher(transacao.descricao()).find()) {
      return false;
    }
    String tipo = transacao.tipo().name();
    return consumir(
            contagem, prefixo + chave(transacao.data(), tipo, transacao.valor().add(UM_CENTAVO)))
        || consumir(
            contagem,
            prefixo + chave(transacao.data(), tipo, transacao.valor().subtract(UM_CENTAVO)));
  }

  private boolean consumir(Map<String, Integer> contagem, String chave) {
    Integer restante = contagem.get(chave);
    if (restante == null || restante == 0) {
      return false;
    }
    contagem.put(chave, restante - 1);
    return true;
  }

  private String chave(TransacaoLida transacao) {
    return chave(transacao.data(), transacao.tipo().name(), transacao.valor());
  }

  private String chave(LancamentoFinanceiroResponse lancamento) {
    LocalDate data =
        lancamento.dataCompra() != null
            ? lancamento.dataCompra()
            : Objects.requireNonNullElse(
                lancamento.dataPagamento(),
                Objects.requireNonNullElse(
                    lancamento.dataVencimento(), lancamento.dataCompetencia()));
    return chave(data, lancamento.tipo().name(), lancamento.valor());
  }

  private String chave(LocalDate data, String tipo, BigDecimal valor) {
    return data + "|" + tipo + "|" + valor.setScale(2, RoundingMode.HALF_UP).toPlainString();
  }

  private List<SelecaoItemExtratoRequest> selecoes(String json) {
    if (json.length() > 200000) {
      throw new BusinessException("Seleção de transações muito grande.");
    }
    SelecaoItemExtratoRequest[] selecoes;
    try {
      selecoes = objectMapper.readValue(json, SelecaoItemExtratoRequest[].class);
    } catch (RuntimeException exception) {
      throw new BusinessException("A seleção de transações está em formato inválido.");
    }
    if (selecoes == null || selecoes.length == 0 || selecoes.length > LIMITE_TRANSACOES) {
      throw new BusinessException("Selecione entre 1 e 1.000 transações para importar.");
    }
    return Arrays.asList(selecoes);
  }

  private String hash(String texto) {
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256").digest(texto.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException exception) {
      throw new IllegalStateException(exception);
    }
  }
}
