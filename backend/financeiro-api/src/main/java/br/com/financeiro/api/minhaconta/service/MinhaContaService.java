package br.com.financeiro.api.minhaconta.service;

import br.com.financeiro.api.autenticacao.service.ConfirmacaoDeEmailService;
import br.com.financeiro.api.autenticacao.service.RedefinicaoDeSenhaService;
import br.com.financeiro.api.autenticacao.service.SessaoService;
import br.com.financeiro.api.categoria.service.CategoriaService;
import br.com.financeiro.api.common.exception.BusinessException;
import br.com.financeiro.api.configuracaoinicial.service.ConfiguracaoInicialService;
import br.com.financeiro.api.conta.service.ContaService;
import br.com.financeiro.api.importacao.service.ItemImportadoService;
import br.com.financeiro.api.lancamentofinanceiro.service.LancamentoFinanceiroService;
import br.com.financeiro.api.meta.service.MetaService;
import br.com.financeiro.api.minhaconta.dto.ExcluirContaRequest;
import br.com.financeiro.api.minhaconta.dto.MeusDadosResponse;
import br.com.financeiro.api.minhaconta.dto.UsuarioExportado;
import br.com.financeiro.api.minhaconta.mapper.MeusDadosMapper;
import br.com.financeiro.api.orcamento.service.OrcamentoService;
import br.com.financeiro.api.transferencia.service.TransferenciaService;
import br.com.financeiro.api.usuario.entity.Usuario;
import br.com.financeiro.api.usuario.service.UsuarioService;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MinhaContaService {

  private final UsuarioService usuarioService;
  private final ConfiguracaoInicialService configuracaoInicialService;
  private final ContaService contaService;
  private final CategoriaService categoriaService;
  private final LancamentoFinanceiroService lancamentoFinanceiroService;
  private final TransferenciaService transferenciaService;
  private final OrcamentoService orcamentoService;
  private final MetaService metaService;
  private final ItemImportadoService itemImportadoService;
  private final SessaoService sessaoService;
  private final RedefinicaoDeSenhaService redefinicaoDeSenhaService;
  private final ConfirmacaoDeEmailService confirmacaoDeEmailService;
  private final MeusDadosMapper mapper;
  private final Clock clock;

  @Transactional(readOnly = true)
  public MeusDadosResponse exportar(UUID usuarioId) {
    Usuario usuario = usuarioService.buscar(usuarioId);
    return new MeusDadosResponse(
        OffsetDateTime.now(clock),
        new UsuarioExportado(
            usuario.getNome(),
            usuario.getEmail(),
            usuario.getEmailConfirmadoEm(),
            usuario.getCriadoEm(),
            usuarioService.listarProvedores(usuarioId)),
        configuracaoInicialService.buscar(usuarioId).rendaPassivaDesejada(),
        mapper.paraContas(contaService.listarTodasDoUsuario(usuarioId)),
        mapper.paraCategorias(categoriaService.listarTodasDoUsuario(usuarioId)),
        mapper.paraLancamentos(lancamentoFinanceiroService.listarTodosDoUsuario(usuarioId)),
        mapper.paraTransferencias(transferenciaService.listarTodasDoUsuario(usuarioId)),
        mapper.paraPrevistos(orcamentoService.listarTodosDoUsuario(usuarioId)),
        mapper.paraMetas(metaService.listarTodasDoUsuario(usuarioId)),
        mapper.paraMovimentos(metaService.listarMovimentosDoUsuario(usuarioId)));
  }

  @Transactional
  public void excluir(UUID usuarioId, ExcluirContaRequest request) {
    Usuario usuario = usuarioService.buscar(usuarioId);
    if (!usuario.getEmail().equalsIgnoreCase(request.email().trim())) {
      throw new BusinessException("O e-mail digitado não é o desta conta.");
    }

    sessaoService.encerrarTodas(usuarioId);
    redefinicaoDeSenhaService.cancelarPendentes(usuarioId);
    confirmacaoDeEmailService.cancelarPendentes(usuarioId);
    contaService.anonimizarDoUsuario(usuarioId);
    categoriaService.anonimizarDoUsuario(usuarioId);
    lancamentoFinanceiroService.anonimizarDoUsuario(usuarioId);
    transferenciaService.anonimizarDoUsuario(usuarioId);
    metaService.anonimizarDoUsuario(usuarioId);
    itemImportadoService.anonimizarDoUsuario(usuarioId);
    usuarioService.anonimizar(usuarioId, OffsetDateTime.now(clock));
  }
}
