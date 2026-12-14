package br.com.financeiro.api.autenticacao.service;

import br.com.financeiro.api.autenticacao.dto.ConfirmarEmailRequest;
import br.com.financeiro.api.autenticacao.entity.ConfirmacaoDeEmail;
import br.com.financeiro.api.autenticacao.repository.ConfirmacaoDeEmailRepository;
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
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ConfirmacaoDeEmailService {

  private static final Duration VALIDADE_DO_LINK = Duration.ofHours(24);
  private static final String LINK_INVALIDO =
      "Este link de confirmação é inválido ou já expirou. Peça um novo dentro do app.";

  private final ConfirmacaoDeEmailRepository confirmacaoDeEmailRepository;
  private final UsuarioService usuarioService;
  private final LimitadorDeTentativas limitadorDeTentativas;
  private final ApplicationEventPublisher publicadorDeEventos;
  private final EmailPropriedades emailPropriedades;
  private final Clock clock;

  @Transactional
  public void enviarLink(Usuario usuario) {
    OffsetDateTime agora = OffsetDateTime.now(clock);
    confirmacaoDeEmailRepository.encerrarPendentes(usuario.getId(), agora);

    String token = TokenAleatorio.gerar();
    confirmacaoDeEmailRepository.save(
        ConfirmacaoDeEmail.builder()
            .usuario(usuario)
            .tokenHash(TokenAleatorio.resumir(token))
            .expiraEm(agora.plus(VALIDADE_DO_LINK))
            .build());

    String link = emailPropriedades.urlDoApp() + "/confirmar-email#token=" + token;
    publicadorDeEventos.publishEvent(montarEmail(usuario, link));
  }

  @Transactional
  public void reenviar(UUID usuarioId) {
    limitadorDeTentativas.consumir(
        TipoTentativa.REENVIO_DE_CONFIRMACAO_POR_USUARIO, usuarioId.toString());
    Usuario usuario = usuarioService.buscar(usuarioId);

    if (usuario.getEmailConfirmadoEm() == null) {
      enviarLink(usuario);
    }
  }

  @Transactional
  public void confirmar(ConfirmarEmailRequest request, String ip) {
    limitadorDeTentativas.verificar(TipoTentativa.CONFIRMACAO_POR_IP, ip);
    OffsetDateTime agora = OffsetDateTime.now(clock);

    ConfirmacaoDeEmail confirmacao =
        confirmacaoDeEmailRepository
            .buscarParaUsar(TokenAleatorio.resumir(request.token()))
            .filter(encontrada -> encontrada.getEncerradaEm() == null)
            .filter(encontrada -> encontrada.getExpiraEm().isAfter(agora))
            .orElseThrow(
                () -> {
                  limitadorDeTentativas.registrar(TipoTentativa.CONFIRMACAO_POR_IP, ip);
                  return new BusinessException(LINK_INVALIDO);
                });

    Usuario usuario = confirmacao.getUsuario();
    if (usuario.getEmailConfirmadoEm() == null) {
      usuario.setEmailConfirmadoEm(agora);
      usuarioService.salvar(usuario);
    }
    confirmacaoDeEmailRepository.encerrarPendentes(usuario.getId(), agora);
  }

  @Transactional
  public void cancelarPendentes(UUID usuarioId) {
    confirmacaoDeEmailRepository.encerrarPendentes(usuarioId, OffsetDateTime.now(clock));
  }

  private static MensagemDeEmail montarEmail(Usuario usuario, String link) {
    return MensagemDeEmail.comBotao(
        usuario.getEmail(),
        "Confirme seu e-mail",
        usuario.getNome(),
        "Falta só confirmar que este e-mail é seu. O link vale por 24 horas.",
        "Confirmar e-mail",
        link,
        "Se você não criou uma conta no financeiro, ignore este e-mail.");
  }
}
