package br.com.financeiro.api.autenticacao.docs;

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
import br.com.financeiro.api.security.UsuarioLogado;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestBody;

@Tag(name = "Autenticação", description = "Cadastro, login e renovação do token")
public interface AutenticacaoApiDoc {

  @Operation(
      summary = "Cadastrar usuário",
      description =
          "Cria o usuário e já devolve os tokens, sem precisar de um login em seguida. A senha"
              + " precisa de 8 caracteres ou mais, com ao menos uma letra e um número.")
  @SecurityRequirements
  @ApiResponse(responseCode = "201", description = "Usuário cadastrado")
  @ApiResponse(responseCode = "400", description = "Dados inválidos, com fieldErrors por campo")
  @ApiResponse(responseCode = "409", description = "Já existe uma conta com este e-mail")
  @ApiResponse(
      responseCode = "429",
      description =
          "Muitos cadastros saindo do mesmo endereço; o header Retry-After diz em quantos"
              + " segundos tentar de novo")
  ResponseEntity<TokenResponse> cadastrar(
      @Valid @RequestBody CadastroRequest request, HttpServletRequest requisicao);

  @Operation(
      summary = "Entrar",
      description =
          "Troca e-mail e senha por um par de tokens. Depois de 5 senhas erradas para o mesmo"
              + " e-mail, ou de muitas erradas saindo do mesmo endereço, o login fica bloqueado"
              + " por 15 minutos. Entrar com a senha certa zera a contagem do e-mail.")
  @SecurityRequirements
  @ApiResponse(responseCode = "200", description = "Login efetuado")
  @ApiResponse(responseCode = "401", description = "E-mail ou senha inválidos, ou usuário inativo")
  @ApiResponse(
      responseCode = "429",
      description =
          "Muitas tentativas erradas; o header Retry-After diz em quantos segundos tentar de novo")
  ResponseEntity<TokenResponse> login(
      @Valid @RequestBody LoginRequest request, HttpServletRequest requisicao);

  @Operation(
      summary = "Entrar com Google",
      description =
          "Recebe o ID token do Google Identity Services e o valida com as chaves públicas do"
              + " Google (assinatura, emissor, validade, público igual ao Client ID e e-mail"
              + " confirmado). Se a conta Google já está ligada, entra; se o e-mail já tem conta,"
              + " liga a conta Google a ela; senão, cria o usuário com o nome do Google. Se a"
              + " conta existente ainda não tinha o e-mail confirmado, o Google confirma e a senha"
              + " dela é apagada, porque pode ter sido criada por outra pessoa.")
  @SecurityRequirements
  @ApiResponse(responseCode = "200", description = "Login efetuado")
  @ApiResponse(responseCode = "400", description = "Login com Google não configurado no servidor")
  @ApiResponse(
      responseCode = "401",
      description = "Token do Google inválido, e-mail não confirmado ou usuário inativo")
  @ApiResponse(
      responseCode = "429",
      description =
          "Muitos tokens inválidos saindo do mesmo endereço; o header Retry-After diz em quantos"
              + " segundos tentar de novo")
  ResponseEntity<TokenResponse> entrarComGoogle(
      @Valid @RequestBody EntrarComGoogleRequest request, HttpServletRequest requisicao);

  @Operation(
      summary = "Configuração das telas de acesso",
      description = "Informa ao front o Client ID do Google, ou nulo quando ele não está ligado.")
  @SecurityRequirements
  @ApiResponse(responseCode = "200", description = "Configuração devolvida")
  ResponseEntity<ConfiguracaoAutenticacaoResponse> configuracao();

  @Operation(
      summary = "Renovar tokens",
      description = "Troca um refresh token válido por um novo par de tokens.")
  @SecurityRequirements
  @ApiResponse(responseCode = "200", description = "Tokens renovados")
  @ApiResponse(responseCode = "401", description = "Refresh token inválido ou expirado")
  @ApiResponse(
      responseCode = "429",
      description =
          "Muitos refresh tokens inválidos saindo do mesmo endereço; o header Retry-After diz em"
              + " quantos segundos tentar de novo")
  ResponseEntity<TokenResponse> renovar(
      @Valid @RequestBody RefreshTokenRequest request, HttpServletRequest requisicao);

  @Operation(
      summary = "Esqueci minha senha",
      description =
          "Se o e-mail tem conta ativa, envia um link para criar uma nova senha, válido por 30"
              + " minutos e de uso único. Um pedido novo cancela o link anterior. A resposta é a"
              + " mesma exista ou não a conta, para não revelar quem está cadastrado. Até 3"
              + " pedidos por e-mail a cada hora.")
  @SecurityRequirements
  @ApiResponse(responseCode = "204", description = "Pedido recebido")
  @ApiResponse(responseCode = "400", description = "E-mail inválido, com fieldErrors")
  @ApiResponse(
      responseCode = "429",
      description = "Muitos pedidos; o header Retry-After diz em quantos segundos tentar de novo")
  ResponseEntity<Void> esqueciSenha(
      @Valid @RequestBody EsqueciSenhaRequest request, HttpServletRequest requisicao);

  @Operation(
      summary = "Criar nova senha",
      description =
          "Troca a senha usando o código do link enviado por e-mail (o que vem depois de"
              + " #token=). A senha segue as regras do cadastro. Depois disso o link deixa de"
              + " valer, o bloqueio por senhas erradas daquele e-mail é zerado e todas as"
              + " sessões abertas da conta são encerradas.")
  @SecurityRequirements
  @ApiResponse(responseCode = "204", description = "Senha alterada")
  @ApiResponse(
      responseCode = "400",
      description = "Link inválido, já usado ou expirado, ou senha fora das regras")
  @ApiResponse(
      responseCode = "429",
      description =
          "Muitos links inválidos saindo do mesmo endereço; o header Retry-After diz em quantos"
              + " segundos tentar de novo")
  ResponseEntity<Void> redefinirSenha(
      @Valid @RequestBody RedefinirSenhaRequest request, HttpServletRequest requisicao);

  @Operation(
      summary = "Confirmar e-mail",
      description =
          "Confirma o e-mail com o código do link enviado no cadastro (o que vem depois de"
              + " #token=). O link vale por 24 horas e só funciona uma vez.")
  @SecurityRequirements
  @ApiResponse(responseCode = "204", description = "E-mail confirmado")
  @ApiResponse(responseCode = "400", description = "Link inválido, já usado ou expirado")
  @ApiResponse(
      responseCode = "429",
      description =
          "Muitos links inválidos saindo do mesmo endereço; o header Retry-After diz em quantos"
              + " segundos tentar de novo")
  ResponseEntity<Void> confirmarEmail(
      @Valid @RequestBody ConfirmarEmailRequest request, HttpServletRequest requisicao);

  @Operation(
      summary = "Reenviar confirmação de e-mail",
      description =
          "Manda de novo o link de confirmação para o e-mail do usuário logado e cancela o"
              + " anterior. Não faz nada se o e-mail já está confirmado. Até 3 por hora.")
  @ApiResponse(responseCode = "204", description = "Pedido recebido")
  @ApiResponse(responseCode = "401", description = "Token ausente, inválido ou expirado")
  @ApiResponse(
      responseCode = "429",
      description = "Muitos pedidos; o header Retry-After diz em quantos segundos tentar de novo")
  ResponseEntity<Void> reenviarConfirmacao(@UsuarioLogado UUID usuarioId);

  @Operation(summary = "Usuário logado", description = "Devolve os dados do dono do token.")
  @ApiResponse(responseCode = "200", description = "Usuário encontrado")
  @ApiResponse(responseCode = "401", description = "Token ausente, inválido ou expirado")
  ResponseEntity<UsuarioResponse> eu(@UsuarioLogado UUID usuarioId);

  @Operation(
      summary = "Sair",
      description =
          "Encerra no servidor a sessão do refresh token enviado: ele e os tokens de acesso"
              + " dessa sessão deixam de valer na hora. As sessões em outros aparelhos continuam."
              + " Um refresh já inválido ou expirado também recebe 204, porque não há o que"
              + " encerrar.")
  @SecurityRequirements
  @ApiResponse(responseCode = "204", description = "Sessão encerrada")
  @ApiResponse(responseCode = "400", description = "Refresh token ausente")
  ResponseEntity<Void> sair(@Valid @RequestBody RefreshTokenRequest request);
}
