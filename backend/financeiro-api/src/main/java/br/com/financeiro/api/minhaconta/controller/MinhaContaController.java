package br.com.financeiro.api.minhaconta.controller;

import br.com.financeiro.api.minhaconta.docs.MinhaContaApiDoc;
import br.com.financeiro.api.minhaconta.dto.ExcluirContaRequest;
import br.com.financeiro.api.minhaconta.dto.MeusDadosResponse;
import br.com.financeiro.api.minhaconta.service.MinhaContaService;
import br.com.financeiro.api.security.UsuarioLogado;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/minha-conta")
@RequiredArgsConstructor
public class MinhaContaController implements MinhaContaApiDoc {

  private final MinhaContaService minhaContaService;

  @GetMapping("/dados")
  public ResponseEntity<MeusDadosResponse> baixarDados(@UsuarioLogado UUID usuarioId) {
    MeusDadosResponse dados = minhaContaService.exportar(usuarioId);
    String arquivo = "meus-dados-financeiro-" + dados.geradoEm().toLocalDate() + ".json";
    return ResponseEntity.ok()
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.attachment().filename(arquivo).build().toString())
        .body(dados);
  }

  @DeleteMapping
  public ResponseEntity<Void> excluir(
      @UsuarioLogado UUID usuarioId, @Valid @RequestBody ExcluirContaRequest request) {
    minhaContaService.excluir(usuarioId, request);
    return ResponseEntity.noContent().build();
  }
}
