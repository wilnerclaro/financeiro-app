package br.com.financeiro.api.minhaconta.docs;

import br.com.financeiro.api.minhaconta.dto.ExcluirContaRequest;
import br.com.financeiro.api.minhaconta.dto.MeusDadosResponse;
import br.com.financeiro.api.security.UsuarioLogado;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestBody;

@Tag(name = "Minha conta", description = "Baixar os próprios dados e excluir a conta (LGPD)")
public interface MinhaContaApiDoc {

  @Operation(
      summary = "Baixar meus dados",
      description =
          "Devolve, num arquivo JSON para download, todos os dados do usuário logado: conta,"
              + " contas e cartões, categorias, lançamentos, transferências, orçamento e metas.")
  @ApiResponse(responseCode = "200", description = "Arquivo com os dados")
  @ApiResponse(responseCode = "401", description = "Token ausente, inválido ou expirado")
  ResponseEntity<MeusDadosResponse> baixarDados(@UsuarioLogado UUID usuarioId);

  @Operation(
      summary = "Excluir minha conta",
      description =
          "Apaga os dados pessoais e encerra todas as sessões. Nome, e-mail, senha, vínculo"
              + " com o Google e os textos livres (nomes de contas, categorias e metas,"
              + " descrições e observações) são apagados; ficam só números e datas sem ligação"
              + " com a pessoa. O e-mail fica livre para um novo cadastro. Não dá para desfazer.")
  @ApiResponse(responseCode = "204", description = "Conta excluída")
  @ApiResponse(responseCode = "400", description = "E-mail de confirmação vazio ou diferente")
  @ApiResponse(responseCode = "401", description = "Token ausente, inválido ou expirado")
  ResponseEntity<Void> excluir(
      @UsuarioLogado UUID usuarioId, @Valid @RequestBody ExcluirContaRequest request);
}
