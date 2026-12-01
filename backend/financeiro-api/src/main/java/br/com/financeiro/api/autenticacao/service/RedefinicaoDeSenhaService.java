package br.com.financeiro.api.autenticacao.service;

import br.com.financeiro.api.autenticacao.dto.EsqueciSenhaRequest;
import br.com.financeiro.api.autenticacao.dto.RedefinirSenhaRequest;
import br.com.financeiro.api.autenticacao.entity.RedefinicaoDeSenha;
import br.com.financeiro.api.autenticacao.repository.RedefinicaoDeSenhaRepository;
import br.com.financeiro.api.common.email.EmailPropriedades;
import br.com.financeiro.api.common.email.MensagemDeEmail;
import br.com.financeiro.api.common.exception.BusinessException;
import br.com.financeiro.api.security.LimitadorDeTentativas;
import br.com.financeiro.api.security.TipoTentativa;
import br.com.financeiro.api.usuario.entity.Usuario;
import br.com.financeiro.api.usuario.service.UsuarioService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.HtmlUtils;

@Service
@RequiredArgsConstructor
public class RedefinicaoDeSenhaService {

  private static final Duration VALIDADE_DO_LINK = Duration.ofMinutes(30);
  private static final int BYTES_DO_TOKEN = 32;
  private static final String LINK_INVALIDO =
      "Este link para criar uma nova senha é inválido ou já expirou. Peça um novo.";
  private static final String ASSUNTO = "Crie uma nova senha";

  private final RedefinicaoDeSenhaRepository redefinicaoDeSenhaRepository;
  private final UsuarioService usuarioService;
  private final PasswordEncoder passwordEncoder;
  private final LimitadorDeTentativas limitadorDeTentativas;
  private final ApplicationEventPublisher publicadorDeEventos;
  private final EmailPropriedades emailPropriedades;
  private final Clock clock;
  private final SecureRandom geradorDeTokens = new SecureRandom();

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
            .buscarParaUsar(resumir(request.token()))
            .filter(encontrada -> encontrada.getEncerradaEm() == null)
            .filter(encontrada -> encontrada.getExpiraEm().isAfter(agora))
            .orElseThrow(
                () -> {
                  limitadorDeTentativas.registrar(TipoTentativa.REDEFINICAO_POR_IP, ip);
                  return new BusinessException(LINK_INVALIDO);
                });

    Usuario usuario = redefinicao.getUsuario();
    usuario.setSenhaHash(passwordEncoder.encode(request.senha()));
    usuarioService.salvar(usuario);
    redefinicaoDeSenhaRepository.encerrarPendentes(usuario.getId(), agora);
    limitadorDeTentativas.limpar(TipoTentativa.LOGIN_POR_EMAIL, usuario.getEmail());
  }

  private void enviarLink(Usuario usuario) {
    OffsetDateTime agora = OffsetDateTime.now(clock);
    redefinicaoDeSenhaRepository.encerrarPendentes(usuario.getId(), agora);

    String token = gerarToken();
    redefinicaoDeSenhaRepository.save(
        RedefinicaoDeSenha.builder()
            .usuario(usuario)
            .tokenHash(resumir(token))
            .expiraEm(agora.plus(VALIDADE_DO_LINK))
            .build());

    String link = emailPropriedades.urlDoApp() + "/redefinir-senha#token=" + token;
    publicadorDeEventos.publishEvent(montarEmail(usuario, link));
  }

  private String gerarToken() {
    byte[] bytes = new byte[BYTES_DO_TOKEN];
    geradorDeTokens.nextBytes(bytes);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  private static String resumir(String token) {
    try {
      byte[] resumo =
          MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(resumo);
    } catch (NoSuchAlgorithmException exception) {
      throw new IllegalStateException("SHA-256 indisponível na JVM.", exception);
    }
  }

  private static MensagemDeEmail montarEmail(Usuario usuario, String link) {
    String texto =
        """
        Olá, %s.

        Recebemos um pedido para criar uma nova senha na sua conta do financeiro. \
        Abra o link abaixo para continuar. Ele vale por 30 minutos e só funciona uma vez.

        %s

        Se não foi você que pediu, ignore este e-mail. Sua senha atual continua valendo.
        """
            .formatted(usuario.getNome(), link);

    String html =
        """
        <!doctype html>
        <html lang="pt-BR">
        <body style="margin:0;padding:24px;background:#eceee8;font-family:Arial,sans-serif;\
        color:#10231c">
        <div style="max-width:480px;margin:0 auto;background:#ffffff;border-radius:12px;\
        padding:32px">
        <p style="font-size:20px;font-weight:bold;margin:0 0 16px">Crie uma nova senha</p>
        <p style="font-size:15px;line-height:22px;margin:0 0 16px">Olá, %s.</p>
        <p style="font-size:15px;line-height:22px;margin:0 0 24px">Recebemos um pedido para \
        criar uma nova senha na sua conta do financeiro. O botão abaixo vale por 30 minutos e só \
        funciona uma vez.</p>
        <p style="margin:0 0 24px"><a href="%s" style="display:inline-block;background:#10231c;\
        color:#ffffff;text-decoration:none;font-weight:bold;padding:12px 20px;\
        border-radius:8px">Criar nova senha</a></p>
        <p style="font-size:13px;line-height:20px;color:#4f5a55;margin:0">Se não foi você que \
        pediu, ignore este e-mail. Sua senha atual continua valendo.</p>
        </div>
        </body>
        </html>
        """
            .formatted(HtmlUtils.htmlEscape(usuario.getNome()), HtmlUtils.htmlEscape(link));

    return new MensagemDeEmail(usuario.getEmail(), ASSUNTO, texto, html);
  }
}
