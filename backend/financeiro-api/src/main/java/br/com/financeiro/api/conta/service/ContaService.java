package br.com.financeiro.api.conta.service;

import br.com.financeiro.api.common.exception.BusinessException;
import br.com.financeiro.api.common.exception.ResourceNotFoundException;
import br.com.financeiro.api.common.util.Dinheiro;
import br.com.financeiro.api.common.util.NormalizadorTexto;
import br.com.financeiro.api.conta.dto.AtualizarContaRequest;
import br.com.financeiro.api.conta.dto.CartaoDaContaRequest;
import br.com.financeiro.api.conta.dto.ContaResponse;
import br.com.financeiro.api.conta.dto.CorrigirSaldoInicialContaRequest;
import br.com.financeiro.api.conta.dto.CriarContaRequest;
import br.com.financeiro.api.conta.dto.ResumoContasResponse;
import br.com.financeiro.api.conta.entity.Conta;
import br.com.financeiro.api.conta.enums.TipoConta;
import br.com.financeiro.api.conta.mapper.ContaMapper;
import br.com.financeiro.api.conta.repository.ContaRepository;
import br.com.financeiro.api.usuario.entity.Usuario;
import br.com.financeiro.api.usuario.service.UsuarioService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.hibernate.Hibernate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ContaService {

  private final ContaRepository contaRepository;
  private final UsuarioService usuarioService;
  private final ContaMapper contaMapper;
  private final EntityManager entityManager;

  @Transactional
  public ContaResponse criar(UUID usuarioId, CriarContaRequest request) {
    Usuario usuario = usuarioService.buscar(usuarioId);
    String nomeNormalizado = NormalizadorTexto.normalizarNome(request.nome());

    validarDuplicidade(usuarioId, nomeNormalizado, null);
    validarDiasDaFatura(request.tipo(), request.diaFechamento(), request.diaVencimento());
    validarLigacao(request.tipo(), request.contaPagamentoId(), request.cartao());

    Conta conta = contaMapper.paraEntity(request);
    conta.setUsuario(usuario);
    conta.setNome(nomeNormalizado);
    conta.setSaldoAtual(request.saldoInicial());
    conta.setAtiva(true);
    definirDiasDaFatura(conta, request.tipo(), request.diaFechamento(), request.diaVencimento());
    conta.setContaPagamento(buscarContaPagamento(request.contaPagamentoId(), usuarioId, null));

    Conta contaSalva = contaRepository.saveAndFlush(conta);
    if (request.cartao() != null) {
      criarCartaoLigado(contaSalva, request.cartao());
    }
    return contaMapper.paraResponse(contaSalva);
  }

  @Transactional(readOnly = true)
  public Page<ContaResponse> listar(
      UUID usuarioId, TipoConta tipoConta, Boolean ativa, Pageable pageable) {
    usuarioService.buscar(usuarioId);
    return contaRepository
        .buscarPorFiltros(usuarioId, tipoConta, ativa, pageable)
        .map(contaMapper::paraResponse);
  }

  @Transactional(readOnly = true)
  public ContaResponse buscarPorId(UUID id, UUID usuarioId) {
    Conta conta = buscarContaDoUsuario(id, usuarioId);
    return contaMapper.paraResponse(conta);
  }

  @Transactional
  public ContaResponse atualizar(UUID id, UUID usuarioId, AtualizarContaRequest request) {
    Conta conta = buscarContaDoUsuario(id, usuarioId);
    String nomeNormalizado = NormalizadorTexto.normalizarNome(request.nome());

    validarDuplicidade(usuarioId, nomeNormalizado, id);
    validarDiasDaFatura(request.tipo(), request.diaFechamento(), request.diaVencimento());
    validarLigacao(request.tipo(), request.contaPagamentoId(), request.cartao());
    validarMudancaDeTipo(conta, request.tipo());
    Optional<Conta> cartaoLigado = contaRepository.buscarCartaoAtivoLigado(id, usuarioId, null);
    if (cartaoLigado.isPresent() && !request.tipo().ehBancaria()) {
      throw new BusinessException(
          "Esta conta tem um cartão ligado. Desligue o cartão antes de mudar o tipo da conta.");
    }

    conta.setNome(nomeNormalizado);
    conta.setTipo(request.tipo());
    definirDiasDaFatura(conta, request.tipo(), request.diaFechamento(), request.diaVencimento());
    conta.setContaPagamento(buscarContaPagamento(request.contaPagamentoId(), usuarioId, id));
    if (request.cartao() != null) {
      cartaoLigado.ifPresentOrElse(
          cartao ->
              definirDiasDaFatura(
                  cartao,
                  TipoConta.CARTAO_CREDITO,
                  request.cartao().diaFechamento(),
                  request.cartao().diaVencimento()),
          () -> criarCartaoLigado(conta, request.cartao()));
    }
    contaRepository.flush();

    return contaMapper.paraResponse(conta);
  }

  @Transactional
  public ContaResponse corrigirSaldoInicial(
      UUID id, UUID usuarioId, CorrigirSaldoInicialContaRequest request) {
    Conta conta = buscarContaDoUsuario(id, usuarioId);
    travar(conta);
    BigDecimal saldoMovimentado = contaRepository.calcularSaldoMovimentado(id, usuarioId);

    conta.setSaldoInicial(request.saldoInicial());
    conta.setSaldoAtual(request.saldoInicial().add(saldoMovimentado));
    contaRepository.flush();

    return contaMapper.paraResponse(conta);
  }

  @Transactional
  public void inativar(UUID id, UUID usuarioId) {
    Conta conta = buscarContaDoUsuario(id, usuarioId);
    conta.setAtiva(false);
  }

  @Transactional
  public ContaResponse ativar(UUID id, UUID usuarioId) {
    Conta conta = buscarContaDoUsuario(id, usuarioId);
    if (!Boolean.TRUE.equals(conta.getAtiva()) && conta.getContaPagamento() != null) {
      validarCartaoUnico(conta.getContaPagamento(), usuarioId, id);
    }
    conta.setAtiva(true);
    contaRepository.flush();

    return contaMapper.paraResponse(conta);
  }

  @Transactional(readOnly = true)
  public Conta buscarConta(UUID contaId, UUID usuarioId) {
    return buscarContaDoUsuario(contaId, usuarioId);
  }

  @Transactional(readOnly = true)
  public Conta buscarContaAtiva(UUID contaId, UUID usuarioId) {
    Conta conta = buscarContaDoUsuario(contaId, usuarioId);

    if (!Boolean.TRUE.equals(conta.getAtiva())) {
      throw new BusinessException("A conta informada está inativa.");
    }

    return conta;
  }

  @Transactional(readOnly = true)
  public Optional<Conta> buscarContaLigada(Conta conta) {
    if (conta.ehCartaoDeCredito()) {
      return Optional.ofNullable(conta.getContaPagamento())
          .map(ligada -> Hibernate.unproxy(ligada, Conta.class))
          .filter(ligada -> Boolean.TRUE.equals(ligada.getAtiva()));
    }
    return contaRepository.buscarCartaoAtivoLigado(conta.getId(), conta.getUsuario().getId(), null);
  }

  @Transactional(readOnly = true)
  public void validarContaDoUsuario(UUID contaId, UUID usuarioId) {
    if (contaId != null) {
      buscarContaDoUsuario(contaId, usuarioId);
    }
  }

  @Transactional(readOnly = true)
  public ResumoContasResponse resumir(UUID usuarioId) {
    List<ResumoContasResponse.TotalPorTipo> porTipo =
        contaRepository.somarPorTipo(usuarioId).stream()
            .map(
                t ->
                    new ResumoContasResponse.TotalPorTipo(
                        t.getTipo(), Dinheiro.arredondar(t.getTotal()), t.getQuantidade()))
            .toList();
    BigDecimal patrimonio =
        porTipo.stream()
            .map(ResumoContasResponse.TotalPorTipo::total)
            .reduce(Dinheiro.ZERO, BigDecimal::add);
    return new ResumoContasResponse(patrimonio, porTipo);
  }

  @Transactional
  public void creditar(Conta conta, BigDecimal valor) {
    travar(conta);
    conta.creditar(valor);
  }

  @Transactional
  public void debitar(Conta conta, BigDecimal valor) {
    travar(conta);
    conta.debitar(valor);
  }

  @Transactional
  public void travar(Conta... contas) {
    List<Conta> aTravar =
        Stream.of(contas)
            .map(conta -> Hibernate.unproxy(conta, Conta.class))
            .distinct()
            .sorted(Comparator.comparing(Conta::getId))
            .filter(conta -> entityManager.getLockMode(conta) != LockModeType.PESSIMISTIC_WRITE)
            .toList();

    if (aTravar.isEmpty()) {
      return;
    }

    entityManager.flush();
    aTravar.forEach(conta -> entityManager.refresh(conta, LockModeType.PESSIMISTIC_WRITE));
  }

  @Transactional(readOnly = true)
  public BigDecimal somarSaldoEmContas(UUID usuarioId) {
    return contaRepository.somarSaldoEmContas(usuarioId);
  }

  @Transactional(readOnly = true)
  public BigDecimal somarSaldoInvestido(UUID usuarioId) {
    return contaRepository.somarSaldoInvestido(usuarioId);
  }

  @Transactional(readOnly = true)
  public List<Conta> listarTodasDoUsuario(UUID usuarioId) {
    return contaRepository.buscarTodasDoUsuario(usuarioId);
  }

  @Transactional
  public void anonimizarDoUsuario(UUID usuarioId) {
    contaRepository.anonimizarDoUsuario(usuarioId);
  }

  private void validarDiasDaFatura(TipoConta tipo, Integer diaFechamento, Integer diaVencimento) {
    if (TipoConta.CARTAO_CREDITO.equals(tipo) && (diaFechamento == null || diaVencimento == null)) {
      throw new BusinessException(
          "Cartão de crédito exige o dia de fechamento e o dia de vencimento da fatura.");
    }
  }

  private void definirDiasDaFatura(
      Conta conta, TipoConta tipo, Integer diaFechamento, Integer diaVencimento) {
    boolean cartao = TipoConta.CARTAO_CREDITO.equals(tipo);
    conta.setDiaFechamento(cartao ? diaFechamento : null);
    conta.setDiaVencimento(cartao ? diaVencimento : null);
  }

  private void validarLigacao(TipoConta tipo, UUID contaPagamentoId, CartaoDaContaRequest cartao) {
    if (contaPagamentoId != null && !TipoConta.CARTAO_CREDITO.equals(tipo)) {
      throw new BusinessException("Só um cartão de crédito pode ser ligado a outra conta.");
    }
    if (cartao != null && !tipo.ehBancaria()) {
      throw new BusinessException("Só conta corrente ou poupança pode ter um cartão ligado.");
    }
  }

  private Conta buscarContaPagamento(UUID contaPagamentoId, UUID usuarioId, UUID cartaoId) {
    if (contaPagamentoId == null) {
      return null;
    }
    Conta contaPagamento = buscarContaAtiva(contaPagamentoId, usuarioId);
    if (!contaPagamento.ehContaBancaria()) {
      throw new BusinessException("O cartão só pode ser ligado a uma conta corrente ou poupança.");
    }
    validarCartaoUnico(contaPagamento, usuarioId, cartaoId);
    return contaPagamento;
  }

  private void validarCartaoUnico(Conta contaPagamento, UUID usuarioId, UUID cartaoId) {
    if (contaRepository
        .buscarCartaoAtivoLigado(contaPagamento.getId(), usuarioId, cartaoId)
        .isPresent()) {
      throw new BusinessException(
          "A conta %s já tem um cartão ligado.".formatted(contaPagamento.getNome()));
    }
  }

  private void criarCartaoLigado(Conta conta, CartaoDaContaRequest pedido) {
    String nome = "Cartão " + conta.getNome();
    nome = nome.substring(0, Math.min(nome.length(), 100));
    if (contaRepository.existeContaDuplicada(conta.getUsuario().getId(), nome, null)) {
      throw new BusinessException(
          ("Já existe uma conta chamada \"%s\". Para usar esse cartão, edite-o e escolha %s"
                  + " como a conta que paga a fatura.")
              .formatted(nome, conta.getNome()));
    }
    Conta cartao =
        Conta.builder()
            .usuario(conta.getUsuario())
            .nome(nome)
            .tipo(TipoConta.CARTAO_CREDITO)
            .saldoInicial(BigDecimal.ZERO)
            .saldoAtual(BigDecimal.ZERO)
            .ativa(true)
            .diaFechamento(pedido.diaFechamento())
            .diaVencimento(pedido.diaVencimento())
            .contaPagamento(conta)
            .build();
    contaRepository.save(cartao);
  }

  private void validarMudancaDeTipo(Conta conta, TipoConta novoTipo) {
    boolean mudaCartao = conta.ehCartaoDeCredito() != TipoConta.CARTAO_CREDITO.equals(novoTipo);
    if (mudaCartao && contaRepository.possuiLancamentos(conta.getId())) {
      throw new BusinessException(
          "Não é possível transformar em cartão de crédito, ou deixar de ser cartão, "
              + "uma conta que já tem lançamentos.");
    }
  }

  private Conta buscarContaDoUsuario(UUID contaId, UUID usuarioId) {
    return contaRepository
        .buscarPorIdEUsuarioId(contaId, usuarioId)
        .orElseThrow(() -> new ResourceNotFoundException("Conta não encontrada."));
  }

  private void validarDuplicidade(UUID usuarioId, String nome, UUID contaIdIgnorada) {
    boolean duplicada = contaRepository.existeContaDuplicada(usuarioId, nome, contaIdIgnorada);

    if (duplicada) {
      throw new BusinessException("Já existe uma conta com esse nome para este usuário.");
    }
  }
}
