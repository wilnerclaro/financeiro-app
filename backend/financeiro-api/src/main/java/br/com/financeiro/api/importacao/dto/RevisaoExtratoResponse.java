package br.com.financeiro.api.importacao.dto;

import br.com.financeiro.api.importacao.enums.FormatoExtrato;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record RevisaoExtratoResponse(
    FormatoExtrato formato,
    @Schema(description = "Banco reconhecido no arquivo; nulo no OFX.") String banco,
    @Schema(
            description =
                "Vencimento da fatura quando o arquivo é uma fatura de cartão; nulo no extrato"
                    + " de conta. Todas as compras entram nesta fatura.")
        LocalDate vencimentoDaFatura,
    @Schema(
            description =
                "Conta onde os itens entram. Pode ser o cartão ligado à conta escolhida, quando o"
                    + " arquivo é fatura, ou a conta que paga o cartão, quando é extrato.")
        UUID contaId,
    String nomeConta,
    List<ItemExtratoResponse> itens,
    String moeda) {}
