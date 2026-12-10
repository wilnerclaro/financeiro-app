package br.com.financeiro.api.importacao.service;

import br.com.financeiro.api.importacao.repository.ItemImportadoRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ItemImportadoService {

  private final ItemImportadoRepository itemImportadoRepository;

  @Transactional
  public void anonimizarDoUsuario(UUID usuarioId) {
    itemImportadoRepository.anonimizarDoUsuario(usuarioId);
  }
}
