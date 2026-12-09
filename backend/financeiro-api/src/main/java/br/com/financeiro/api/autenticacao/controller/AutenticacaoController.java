package br.com.financeiro.api.autenticacao.controller;

import br.com.financeiro.api.autenticacao.docs.AutenticacaoApiDoc;
import br.com.financeiro.api.autenticacao.dto.CadastroRequest;
import br.com.financeiro.api.autenticacao.dto.ConfiguracaoAutenticacaoResponse;
import br.com.financeiro.api.autenticacao.dto.ConfirmarEmailRequest;
import br.com.financeiro.api.autenticacao.dto.EntrarComGoogleRequest;
import br.com.financeiro.api.autenticacao.dto.EsqueciSenhaRequest;
import br.com.financeiro.api.autenticacao.dto.LoginRequest;
import br.com.financeiro.api.autenticacao.dto.RedefinirSenhaRequest;
import br.com.financeiro.api.autenticacao.dto.RefreshTokenRequest;
import br.com.financeiro.api.autenticacao.dto.TokenResponse;
import br.com.financeiro.api.autenticacao.dto.UsuarioResponse;
import br.com.financeiro.api.autenticacao.service.AutenticacaoService;
import br.com.financeiro.api.autenticacao.service.ConfirmacaoDeEmailService;
import br.com.financeiro.api.autenticacao.service.RedefinicaoDeSenhaService;
import br.com.financeiro.api.security.UsuarioLogado;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AutenticacaoController implements AutenticacaoApiDoc {

  private final AutenticacaoService autenticacaoService;
  private final RedefinicaoDeSenhaService redefinicaoDeSenhaService;
  private final ConfirmacaoDeEmailService confirmacaoDeEmailService;

  @PostMapping("/cadastro")
  public ResponseEntity<TokenResponse> cadastrar(
      @Valid @RequestBody CadastroRequest request, HttpServletRequest requisicao) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(autenticacaoService.cadastrar(request, requisicao.getRemoteAddr()));
  }

  @PostMapping("/login")
  public ResponseEntity<TokenResponse> login(
      @Valid @RequestBody LoginRequest request, HttpServletRequest requisicao) {
    return ResponseEntity.ok(autenticacaoService.login(request, requisicao.getRemoteAddr()));
  }

  @PostMapping("/google")
  public ResponseEntity<TokenResponse> entrarComGoogle(
      @Valid @RequestBody EntrarComGoogleRequest request, HttpServletRequest requisicao) {
    return ResponseEntity.ok(
        autenticacaoService.entrarComGoogle(request, requisicao.getRemoteAddr()));
  }

  @GetMapping("/configuracao")
  public ResponseEntity<ConfiguracaoAutenticacaoResponse> configuracao() {
    return ResponseEntity.ok(autenticacaoService.buscarConfiguracao());
  }

  @PostMapping("/refresh")
  public ResponseEntity<TokenResponse> renovar(
      @Valid @RequestBody RefreshTokenRequest request, HttpServletRequest requisicao) {
    return ResponseEntity.ok(autenticacaoService.renovar(request, requisicao.getRemoteAddr()));
  }

  @PostMapping("/sair")
  public ResponseEntity<Void> sair(@Valid @RequestBody RefreshTokenRequest request) {
    autenticacaoService.sair(request);
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/esqueci-senha")
  public ResponseEntity<Void> esqueciSenha(
      @Valid @RequestBody EsqueciSenhaRequest request, HttpServletRequest requisicao) {
    redefinicaoDeSenhaService.solicitar(request, requisicao.getRemoteAddr());
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/redefinir-senha")
  public ResponseEntity<Void> redefinirSenha(
      @Valid @RequestBody RedefinirSenhaRequest request, HttpServletRequest requisicao) {
    redefinicaoDeSenhaService.redefinir(request, requisicao.getRemoteAddr());
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/confirmar-email")
  public ResponseEntity<Void> confirmarEmail(
      @Valid @RequestBody ConfirmarEmailRequest request, HttpServletRequest requisicao) {
    confirmacaoDeEmailService.confirmar(request, requisicao.getRemoteAddr());
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/reenviar-confirmacao")
  public ResponseEntity<Void> reenviarConfirmacao(@UsuarioLogado UUID usuarioId) {
    confirmacaoDeEmailService.reenviar(usuarioId);
    return ResponseEntity.noContent().build();
  }

  @GetMapping("/eu")
  public ResponseEntity<UsuarioResponse> eu(@UsuarioLogado UUID usuarioId) {
    return ResponseEntity.ok(autenticacaoService.buscarUsuarioLogado(usuarioId));
  }
}
