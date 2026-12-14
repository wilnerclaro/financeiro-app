package br.com.financeiro.api.autenticacao.service;

import br.com.financeiro.api.autenticacao.dto.CadastroRequest;
import br.com.financeiro.api.autenticacao.dto.ConfiguracaoAutenticacaoResponse;
import br.com.financeiro.api.autenticacao.dto.EntrarComGoogleRequest;
import br.com.financeiro.api.autenticacao.dto.LoginRequest;
import br.com.financeiro.api.autenticacao.dto.RefreshTokenRequest;
import br.com.financeiro.api.autenticacao.dto.TokenResponse;
import br.com.financeiro.api.autenticacao.dto.UsuarioResponse;
import br.com.financeiro.api.categoria.service.CategoriasPadraoService;
import br.com.financeiro.api.common.exception.ConflitoException;
import br.com.financeiro.api.common.exception.NaoAutenticadoException;
import br.com.financeiro.api.common.util.NormalizadorTexto;
import br.com.financeiro.api.security.GooglePropriedades;
import br.com.financeiro.api.security.IdentidadeGoogle;
import br.com.financeiro.api.security.LimitadorDeTentativas;
import br.com.financeiro.api.security.SessaoDoToken;
import br.com.financeiro.api.security.TipoTentativa;
import br.com.financeiro.api.security.TokenJwt;
import br.com.financeiro.api.security.VerificadorTokenGoogle;
import br.com.financeiro.api.usuario.entity.Usuario;
import br.com.financeiro.api.usuario.enums.ProvedorIdentidade;
import br.com.financeiro.api.usuario.service.UsuarioService;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AutenticacaoService {

  private static final String CREDENCIAIS_INVALIDAS = "E-mail ou senha inválidos.";
  private static final String REFRESH_INVALIDO = "Refresh token inválido ou expirado.";
  private static final int TAMANHO_MAXIMO_NOME = 120;

  private final UsuarioService usuarioService;
  private final CategoriasPadraoService categoriasPadraoService;
  private final PasswordEncoder passwordEncoder;
  private final TokenJwt tokenJwt;
  private final VerificadorTokenGoogle verificadorTokenGoogle;
  private final GooglePropriedades googlePropriedades;
  private final LimitadorDeTentativas limitadorDeTentativas;
  private final ConfirmacaoDeEmailService confirmacaoDeEmailService;
  private final SessaoService sessaoService;
  private final Clock clock;

  @Transactional
  public TokenResponse cadastrar(CadastroRequest request, String ip) {
    limitadorDeTentativas.consumir(TipoTentativa.CADASTRO_POR_IP, ip);
    String email = normalizarEmail(request.email());

    if (usuarioService.existeComEmail(email)) {
      throw new ConflitoException("Já existe uma conta com este e-mail.");
    }

    Usuario salvo =
        criarUsuario(request.nome(), email, passwordEncoder.encode(request.senha()), null);
    confirmacaoDeEmailService.enviarLink(salvo);
    return emitirTokens(salvo);
  }

  @Transactional
  public TokenResponse entrarComGoogle(EntrarComGoogleRequest request, String ip) {
    IdentidadeGoogle identidade =
        limitandoFalhas(
            TipoTentativa.GOOGLE_POR_IP,
            ip,
            () -> verificadorTokenGoogle.verificar(request.idToken()));

    Usuario usuario =
        usuarioService
            .buscarPorIdentidade(ProvedorIdentidade.GOOGLE, identidade.sujeito())
            .orElseGet(() -> ligarOuCriarUsuarioDoGoogle(identidade));

    validarAtivo(usuario);
    return emitirTokens(usuario);
  }

  @Transactional(readOnly = true)
  public ConfiguracaoAutenticacaoResponse buscarConfiguracao() {
    return new ConfiguracaoAutenticacaoResponse(
        googlePropriedades.configurado() ? googlePropriedades.clientId() : null);
  }

  @Transactional
  public TokenResponse login(LoginRequest request, String ip) {
    String email = normalizarEmail(request.email());
    limitadorDeTentativas.verificar(TipoTentativa.LOGIN_POR_EMAIL, email);
    limitadorDeTentativas.verificar(TipoTentativa.LOGIN_POR_IP, ip);

    Optional<Usuario> encontrado =
        usuarioService
            .buscarPorEmail(email)
            .filter(
                usuario ->
                    usuario.getSenhaHash() != null
                        && passwordEncoder.matches(request.senha(), usuario.getSenhaHash()));

    if (encontrado.isEmpty()) {
      limitadorDeTentativas.registrar(TipoTentativa.LOGIN_POR_EMAIL, email);
      limitadorDeTentativas.registrar(TipoTentativa.LOGIN_POR_IP, ip);
      throw new NaoAutenticadoException(CREDENCIAIS_INVALIDAS);
    }

    limitadorDeTentativas.limpar(TipoTentativa.LOGIN_POR_EMAIL, email);
    Usuario usuario = encontrado.get();
    validarAtivo(usuario);
    return emitirTokens(usuario);
  }

  @Transactional(readOnly = true)
  public TokenResponse renovar(RefreshTokenRequest request, String ip) {
    return limitandoFalhas(
        TipoTentativa.RENOVACAO_POR_IP, ip, () -> renovarSessao(request.refreshToken()));
  }

  @Transactional
  public void sair(RefreshTokenRequest request) {
    try {
      SessaoDoToken sessao = tokenJwt.validarTokenDeRefresh(request.refreshToken());
      sessaoService.encerrar(sessao.sessaoId(), sessao.usuarioId());
    } catch (JwtException exception) {
      return;
    }
  }

  @Transactional(readOnly = true)
  public UsuarioResponse buscarUsuarioLogado(UUID usuarioId) {
    return paraResponse(usuarioService.buscar(usuarioId));
  }

  private <T> T limitandoFalhas(TipoTentativa tipo, String ip, Supplier<T> acao) {
    limitadorDeTentativas.verificar(tipo, ip);
    try {
      return acao.get();
    } catch (NaoAutenticadoException exception) {
      limitadorDeTentativas.registrar(tipo, ip);
      throw exception;
    }
  }

  private TokenResponse renovarSessao(String refreshToken) {
    SessaoDoToken sessao;

    try {
      sessao = tokenJwt.validarTokenDeRefresh(refreshToken);
    } catch (JwtException exception) {
      throw new NaoAutenticadoException(REFRESH_INVALIDO);
    }

    Usuario usuario =
        usuarioService
            .buscarSeExistir(sessao.usuarioId())
            .orElseThrow(() -> new NaoAutenticadoException(REFRESH_INVALIDO));
    validarAtivo(usuario);
    return emitirTokens(usuario, sessao);
  }

  private Usuario ligarOuCriarUsuarioDoGoogle(IdentidadeGoogle identidade) {
    String email = normalizarEmail(identidade.email());
    OffsetDateTime agora = OffsetDateTime.now(clock);
    Usuario usuario =
        usuarioService
            .buscarPorEmail(email)
            .map(existente -> assumirContaNaoConfirmada(existente, agora))
            .orElseGet(() -> criarUsuario(nomeDoGoogle(identidade, email), email, null, agora));
    usuarioService.ligarIdentidade(usuario, ProvedorIdentidade.GOOGLE, identidade.sujeito());
    return usuario;
  }

  private Usuario assumirContaNaoConfirmada(Usuario usuario, OffsetDateTime agora) {
    if (usuario.getEmailConfirmadoEm() != null) {
      return usuario;
    }
    usuario.setSenhaHash(null);
    usuario.setEmailConfirmadoEm(agora);
    sessaoService.encerrarTodas(usuario.getId());
    return usuarioService.salvar(usuario);
  }

  private Usuario criarUsuario(
      String nome, String email, String senhaHash, OffsetDateTime emailConfirmadoEm) {
    Usuario usuario = new Usuario();
    usuario.setNome(NormalizadorTexto.normalizarNome(nome));
    usuario.setEmail(email);
    usuario.setSenhaHash(senhaHash);
    usuario.setAtivo(true);
    usuario.setEmailConfirmadoEm(emailConfirmadoEm);

    Usuario salvo = usuarioService.salvar(usuario);
    categoriasPadraoService.criarPara(salvo.getId());
    return salvo;
  }

  private static String nomeDoGoogle(IdentidadeGoogle identidade, String email) {
    String nome =
        identidade.nome() == null || identidade.nome().isBlank()
            ? email.substring(0, email.indexOf('@'))
            : identidade.nome();
    return nome.length() > TAMANHO_MAXIMO_NOME ? nome.substring(0, TAMANHO_MAXIMO_NOME) : nome;
  }

  private TokenResponse emitirTokens(Usuario usuario) {
    return emitirTokens(usuario, new SessaoDoToken(usuario.getId(), sessaoService.abrir(usuario)));
  }

  private TokenResponse emitirTokens(Usuario usuario, SessaoDoToken sessao) {
    return new TokenResponse(
        tokenJwt.gerarTokenDeAcesso(sessao, usuario.getEmail()),
        tokenJwt.gerarTokenDeRefresh(sessao, usuario.getEmail()),
        "Bearer",
        tokenJwt.duracaoAcessoEmSegundos(),
        paraResponse(usuario));
  }

  private void validarAtivo(Usuario usuario) {
    if (!Boolean.TRUE.equals(usuario.getAtivo())) {
      throw new NaoAutenticadoException("Usuário inativo.");
    }
  }

  private UsuarioResponse paraResponse(Usuario usuario) {
    return new UsuarioResponse(
        usuario.getId(),
        usuario.getNome(),
        usuario.getEmail(),
        usuario.getEmailConfirmadoEm() != null);
  }

  private static String normalizarEmail(String email) {
    return email.trim().toLowerCase(Locale.ROOT);
  }
}
