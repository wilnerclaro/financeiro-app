package br.com.financeiro.api.lancamentofinanceiro.docs;

import br.com.financeiro.api.lancamentofinanceiro.dto.AtualizarLancamentoFinanceiroRequest;
import br.com.financeiro.api.lancamentofinanceiro.dto.CriarLancamentoFinanceiroRequest;
import br.com.financeiro.api.lancamentofinanceiro.dto.FaturaCartaoResponse;
import br.com.financeiro.api.lancamentofinanceiro.dto.LancamentoFinanceiroResponse;
import br.com.financeiro.api.lancamentofinanceiro.dto.LancarRendimentoRequest;
import br.com.financeiro.api.lancamentofinanceiro.dto.PagarFaturaRequest;
import br.com.financeiro.api.lancamentofinanceiro.dto.PagarLancamentoFinanceiroRequest;
import br.com.financeiro.api.lancamentofinanceiro.enums.StatusLancamentoFinanceiro;
import br.com.financeiro.api.lancamentofinanceiro.enums.TipoLancamentoFinanceiro;
import br.com.financeiro.api.security.UsuarioLogado;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

@Tag(name = "Lançamentos Financeiros", description = "Gerenciamento de receitas e despesas")
public interface LancamentoFinanceiroApiDoc {

  @Operation(
      summary = "Criar lançamento",
      description =
          "Cria uma receita ou despesa. Lançamentos pagos movimentam o saldo da conta. Em "
              + "cartão de crédito, dataCompetencia é a data da compra: a API calcula o "
              + "vencimento da fatura e usa esse mês como competência. Com parcelas de 2 a 24, "
              + "a compra no cartão vira uma despesa pendente em cada fatura seguinte, com "
              + "\"(n/total)\" na descrição; os centavos que sobram da divisão ficam na primeira "
              + "parcela e a resposta traz a primeira parcela. Com repetirAte, cria o mesmo "
              + "lançamento a pagar em cada mês seguinte até o mês informado (no máximo 24), "
              + "todos com o mesmo repeticaoId; o primeiro segue a data de pagamento enviada.")
  @ApiResponse(responseCode = "201", description = "Lançamento criado com sucesso")
  @ApiResponse(
      responseCode = "400",
      description = "Requisição inválida ou regra de negócio violada")
  @ApiResponse(responseCode = "404", description = "Usuário, conta ou categoria não encontrada")
  ResponseEntity<LancamentoFinanceiroResponse> criar(
      @UsuarioLogado UUID usuarioId, @Valid @RequestBody CriarLancamentoFinanceiroRequest request);

  @Operation(
      summary = "Lançar rendimento pelo saldo",
      description =
          "Recebe o saldo que o banco mostra para uma conta de investimento e lança a diferença "
              + "para o saldo atual como receita paga na categoria passiva escolhida. Assim o "
              + "rendimento entra no Independenciômetro. Saldo igual ou menor não gera lançamento: "
              + "saque da conta é transferência.")
  @ApiResponse(responseCode = "201", description = "Rendimento lançado")
  @ApiResponse(
      responseCode = "400",
      description =
          "A conta não é de investimento ou está inativa, a categoria não é receita passiva, "
              + "o saldo informado não é maior que o atual ou a data é futura")
  @ApiResponse(responseCode = "404", description = "Conta ou categoria não encontrada")
  ResponseEntity<LancamentoFinanceiroResponse> lancarRendimento(
      @UsuarioLogado UUID usuarioId, @Valid @RequestBody LancarRendimentoRequest request);

  @Operation(
      summary = "Listar lançamentos",
      description = "Lista lançamentos por usuário com filtros opcionais.")
  @ApiResponse(responseCode = "200", description = "Lançamentos listados com sucesso")
  @ApiResponse(responseCode = "400", description = "Período inválido")
  @ApiResponse(responseCode = "404", description = "Usuário, conta ou categoria não encontrada")
  ResponseEntity<Page<LancamentoFinanceiroResponse>> listar(
      @UsuarioLogado UUID usuarioId,
      @RequestParam(required = false) TipoLancamentoFinanceiro tipo,
      @RequestParam(required = false) StatusLancamentoFinanceiro status,
      @RequestParam(required = false) UUID contaId,
      @RequestParam(required = false) UUID categoriaId,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
          LocalDate dataInicio,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
          LocalDate dataFim,
      Pageable pageable);

  @Operation(
      summary = "Buscar lançamento",
      description = "Busca um lançamento financeiro pelo id e usuário.")
  @ApiResponse(responseCode = "200", description = "Lançamento encontrado")
  @ApiResponse(responseCode = "404", description = "Lançamento não encontrado")
  ResponseEntity<LancamentoFinanceiroResponse> buscarPorId(
      @PathVariable UUID id, @UsuarioLogado UUID usuarioId);

  @Operation(
      summary = "Atualizar lançamento",
      description = "Atualiza um lançamento e recalcula o saldo quando necessário.")
  @ApiResponse(responseCode = "200", description = "Lançamento atualizado com sucesso")
  @ApiResponse(
      responseCode = "400",
      description = "Requisição inválida ou regra de negócio violada")
  @ApiResponse(responseCode = "404", description = "Lançamento, conta ou categoria não encontrada")
  ResponseEntity<LancamentoFinanceiroResponse> atualizar(
      @PathVariable UUID id,
      @UsuarioLogado UUID usuarioId,
      @Valid @RequestBody AtualizarLancamentoFinanceiroRequest request);

  @Operation(
      summary = "Pagar lançamento",
      description =
          "Marca um lançamento como pago e movimenta o saldo da conta. O valor é opcional e"
              + " troca o lançado pelo pago de fato, como numa conta de luz.")
  @ApiResponse(responseCode = "200", description = "Lançamento pago com sucesso")
  @ApiResponse(responseCode = "400", description = "Lançamento já pago, cancelado ou data inválida")
  @ApiResponse(responseCode = "404", description = "Lançamento não encontrado")
  ResponseEntity<LancamentoFinanceiroResponse> pagar(
      @PathVariable UUID id,
      @UsuarioLogado UUID usuarioId,
      @Valid @RequestBody PagarLancamentoFinanceiroRequest request);

  @Operation(
      summary = "Cancelar os próximos",
      description =
          "Cancela este lançamento e os seguintes da mesma repetição que ainda estão a pagar."
              + " Os já pagos ficam como estão.")
  @ApiResponse(responseCode = "204", description = "Lançamentos cancelados")
  @ApiResponse(
      responseCode = "400",
      description = "Lançamento que não veio do Repetir, ou nada a pagar para cancelar")
  @ApiResponse(responseCode = "404", description = "Lançamento não encontrado")
  ResponseEntity<Void> cancelarProximos(@PathVariable UUID id, @UsuarioLogado UUID usuarioId);

  @Operation(
      summary = "Cancelar lançamento",
      description = "Cancela um lançamento. Se estiver pago, o saldo é estornado.")
  @ApiResponse(responseCode = "204", description = "Lançamento cancelado com sucesso")
  @ApiResponse(responseCode = "400", description = "Lançamento já cancelado")
  @ApiResponse(responseCode = "404", description = "Lançamento não encontrado")
  ResponseEntity<Void> cancelar(@PathVariable UUID id, @UsuarioLogado UUID usuarioId);

  @Operation(
      summary = "Fatura do cartão",
      description =
          "Lançamentos e total da fatura de um cartão de crédito que vence no mês informado. "
              + "Para pagar, use PATCH /faturas/pagar.")
  @ApiResponse(responseCode = "200", description = "Fatura encontrada")
  @ApiResponse(
      responseCode = "400",
      description = "A conta não é cartão ou a competência é inválida")
  @ApiResponse(responseCode = "404", description = "Conta não encontrada")
  ResponseEntity<FaturaCartaoResponse> buscarFatura(
      @UsuarioLogado UUID usuarioId,
      @RequestParam UUID contaId,
      @RequestParam Integer ano,
      @RequestParam Integer mes);

  @Operation(
      summary = "Pagar fatura do cartão",
      description =
          "Paga de uma vez todas as compras pendentes da fatura que vence no mês informado. "
              + "O valor pendente sai da conta de pagamento por uma transferência para o cartão, "
              + "na mesma operação. Devolve a fatura atualizada.")
  @ApiResponse(responseCode = "200", description = "Fatura paga")
  @ApiResponse(
      responseCode = "400",
      description =
          "A conta não é cartão, a fatura não tem compra pendente, a data é futura ou a conta "
              + "de pagamento é o próprio cartão ou está inativa")
  @ApiResponse(responseCode = "404", description = "Cartão ou conta de pagamento não encontrada")
  ResponseEntity<FaturaCartaoResponse> pagarFatura(
      @UsuarioLogado UUID usuarioId, @Valid @RequestBody PagarFaturaRequest request);
}
