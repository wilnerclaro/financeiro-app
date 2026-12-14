package br.com.financeiro.api.autenticacao.service;

import br.com.financeiro.api.autenticacao.dto.EsqueciSenhaRequest;
import br.com.financeiro.api.autenticacao.dto.RedefinirSenhaRequest;
import br.com.financeiro.api.autenticacao.entity.RedefinicaoDeSenha;
import br.com.financeiro.api.autenticacao.repository.RedefinicaoDeSenhaRepository;
import br.com.financeiro.api.common.email.EmailPropriedades;
import br.com.financeiro.api.common.email.MensagemDeEmail;
import br.com.financeiro.api.common.exception.BusinessException;
import br.com.financeiro.api.common.util.TokenAleatorio;
import br.com.financeiro.api.security.LimitadorDeTentativas;
import br.com.financeiro.api.security.TipoTentativa;
import br.com.financeiro.api.usuario.entity.Usuario;
import br.com.financeiro.api.usuario.service.UsuarioService;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class RedefinicaoDeSenhaService {

  private static final Duration VALIDADE_DO_LINK = Duration.ofMinutes(30);
  private static final String LINK_INVALIDO =
      "Este link para criar uma nova senha é inválido ou já expirou. Peça um novo.";

  private final RedefinicaoDeSenhaRepository redefinicaoDeSenhaRepository;
  private final UsuarioService usuarioService;
  private final SessaoService sessaoService;
  private final PasswordEncoder passwordEncoder;
  private final LimitadorDeTentativas limitadorDeTentativas;
  private final ApplicationEventPublisher publicadorDeEventos;
  private final EmailPropriedades emailPropriedades;
  private final Clock clock;

  @Transactional
  public void solicitar(EsqueciSenhaRequest request, String ip) {
    limitadorDeTentativas.consumir(TipoTentativa.ESQUECI_SENHA_POR_IP, ip);
    String email = request.email().trim().toLowerCase(Locale.ROOT);
    limitadorDeTentativas.consumir(TipoTentativa.ESQUECI_SENHA_POR_EMAIL, email);

    usuarioService
        .buscarPorEmail(email)
        .filter(usuario -> Boolean.TRUE.equals(usuario.getAtivo()))
        .ifPresent(this::enviarLink);
  }

  @Transactional
  public void redefinir(RedefinirSenhaRequest request, String ip) {
    limitadorDeTentativas.verificar(TipoTentativa.REDEFINICAO_POR_IP, ip);
    OffsetDateTime agora = OffsetDateTime.now(clock);

    RedefinicaoDeSenha redefinicao =
        redefinicaoDeSenhaRepository
            .buscarParaUsar(TokenAleatorio.resumir(request.token()))
            .filter(encontrada -> encontrada.getEncerradaEm() == null)
            .filter(encontrada -> encontrada.getExpiraEm().isAfter(agora))
            .orElseThrow(
                () -> {
                  limitadorDeTentativas.registrar(TipoTentativa.REDEFINICAO_POR_IP, ip);
                  return new BusinessException(LINK_INVALIDO);
                });

    Usuario usuario = redefinicao.getUsuario();
    usuario.setSenhaHash(passwordEncoder.encode(request.senha()));
    if (usuario.getEmailConfirmadoEm() == null) {
      usuario.setEmailConfirmadoEm(agora);
    }
    usuarioService.salvar(usuario);
    redefinicaoDeSenhaRepository.encerrarPendentes(usuario.getId(), agora);
    sessaoService.encerrarTodas(usuario.getId());
    limitadorDeTentativas.limpar(TipoTentativa.LOGIN_POR_EMAIL, usuario.getEmail());
  }

  @Transactional
  public void cancelarPendentes(UUID usuarioId) {
    redefinicaoDeSenhaRepository.encerrarPendentes(usuarioId, OffsetDateTime.now(clock));
  }

  private void enviarLink(Usuario usuario) {
    OffsetDateTime agora = OffsetDateTime.now(clock);
    redefinicaoDeSenhaRepository.encerrarPendentes(usuario.getId(), agora);

    String token = TokenAleatorio.gerar();
    redefinicaoDeSenhaRepository.save(
        RedefinicaoDeSenha.builder()
            .usuario(usuario)
            .tokenHash(TokenAleatorio.resumir(token))
            .expiraEm(agora.plus(VALIDADE_DO_LINK))
            .build());

    String link = emailPropriedades.urlDoApp() + "/redefinir-senha#token=" + token;
    publicadorDeEventos.publishEvent(montarEmail(usuario, link));
  }

  private static MensagemDeEmail montarEmail(Usuario usuario, String link) {
    return MensagemDeEmail.comBotao(
        usuario.getEmail(),
        "Crie uma nova senha",
        usuario.getNome(),
        "Recebemos um pedido para criar uma nova senha na sua conta do financeiro. O link vale"
            + " por 30 minutos e só funciona uma vez.",
        "Criar nova senha",
        link,
        "Se não foi você que pediu, ignore este e-mail. Sua senha atual continua valendo.");
  }
}
