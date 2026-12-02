package br.com.financeiro.api.conta.docs;

import br.com.financeiro.api.conta.dto.AtualizarContaRequest;
import br.com.financeiro.api.conta.dto.ContaResponse;
import br.com.financeiro.api.conta.dto.CorrigirSaldoInicialContaRequest;
import br.com.financeiro.api.conta.dto.CriarContaRequest;
import br.com.financeiro.api.conta.dto.ResumoContasResponse;
import br.com.financeiro.api.conta.enums.TipoConta;
import br.com.financeiro.api.security.UsuarioLogado;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

@Tag(name = "Contas", description = "Gerenciamento de contas financeiras")
public interface ContaApiDoc {

  @Operation(summary = "Criar conta", description = "Cria uma conta financeira para um usuário.")
  @ApiResponse(responseCode = "201", description = "Conta criada com sucesso")
  @ApiResponse(responseCode = "400", description = "Requisição inválida ou conta duplicada")
  @ApiResponse(responseCode = "404", description = "Usuário não encontrado")
  ResponseEntity<ContaResponse> criar(
      @UsuarioLogado UUID usuarioId, @Valid @RequestBody CriarContaRequest request);

  @Operation(
      summary = "Listar contas",
      description = "Lista contas por usuário com filtros opcionais.")
  @ApiResponse(responseCode = "200", description = "Contas listadas com sucesso")
  @ApiResponse(responseCode = "404", description = "Usuário não encontrado")
  ResponseEntity<Page<ContaResponse>> listar(
      @UsuarioLogado UUID usuarioId,
      @RequestParam(required = false) TipoConta tipoConta,
      @RequestParam(required = false) Boolean ativa,
      Pageable pageable);

  @Operation(summary = "Buscar conta", description = "Busca uma conta pelo id e usuário.")
  @ApiResponse(responseCode = "200", description = "Conta encontrada")
  @ApiResponse(responseCode = "404", description = "Conta não encontrada")
  ResponseEntity<ContaResponse> buscarPorId(@PathVariable UUID id, @UsuarioLogado UUID usuarioId);

  @Operation(
      summary = "Atualizar conta",
      description =
          "Atualiza nome, tipo, dias da fatura e o cartão ligado. Para inativar ou reativar, use"
              + " DELETE e PATCH /ativar.")
  @ApiResponse(responseCode = "200", description = "Conta atualizada com sucesso")
  @ApiResponse(responseCode = "400", description = "Requisição inválida ou conta duplicada")
  @ApiResponse(responseCode = "404", description = "Conta não encontrada")
  ResponseEntity<ContaResponse> atualizar(
      @PathVariable UUID id,
      @UsuarioLogado UUID usuarioId,
      @Valid @RequestBody AtualizarContaRequest request);

  @Operation(
      summary = "Corrigir saldo inicial",
      description =
          "Altera o saldo inicial e recalcula o saldo atual com base nos lançamentos pagos.")
  @ApiResponse(responseCode = "200", description = "Saldo inicial corrigido com sucesso")
  @ApiResponse(responseCode = "404", description = "Conta não encontrada")
  ResponseEntity<ContaResponse> corrigirSaldoInicial(
      @PathVariable UUID id,
      @UsuarioLogado UUID usuarioId,
      @Valid @RequestBody CorrigirSaldoInicialContaRequest request);

  @Operation(summary = "Inativar conta", description = "Inativa uma conta financeira.")
  @ApiResponse(responseCode = "204", description = "Conta inativada com sucesso")
  @ApiResponse(responseCode = "404", description = "Conta não encontrada")
  ResponseEntity<Void> inativar(@PathVariable UUID id, @UsuarioLogado UUID usuarioId);

  @Operation(summary = "Ativar conta", description = "Reativa uma conta financeira.")
  @ApiResponse(responseCode = "200", description = "Conta ativada com sucesso")
  @ApiResponse(responseCode = "404", description = "Conta não encontrada")
  ResponseEntity<ContaResponse> ativar(@PathVariable UUID id, @UsuarioLogado UUID usuarioId);

  @Operation(
      summary = "Resumo das contas",
      description = "Patrimônio nas contas ativas e o total por tipo de conta.")
  @ApiResponse(responseCode = "200", description = "Resumo das contas")
  ResponseEntity<ResumoContasResponse> resumir(@UsuarioLogado UUID usuarioId);
}
