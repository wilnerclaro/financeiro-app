package br.com.financeiro.api.importacao.dto;

import br.com.financeiro.api.importacao.enums.FormatoExtrato;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;

public record RevisaoExtratoResponse(
    FormatoExtrato formato,
    @Schema(description = "Banco reconhecido no arquivo; nulo no OFX.") String banco,
    @Schema(
            description =
                "Vencimento da fatura quando o arquivo é uma fatura de cartão; nulo no extrato"
                    + " de conta. Todas as compras entram nesta fatura.")
        LocalDate vencimentoDaFatura,
    List<ItemExtratoResponse> itens,
    String moeda) {}
