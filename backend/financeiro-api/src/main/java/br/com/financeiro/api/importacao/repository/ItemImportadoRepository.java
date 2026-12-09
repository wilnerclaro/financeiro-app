package br.com.financeiro.api.importacao.repository;

import br.com.financeiro.api.importacao.entity.ItemImportado;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ItemImportadoRepository extends JpaRepository<ItemImportado, UUID> {
  Optional<ItemImportado> findByUsuarioIdAndContaIdAndIdentificador(
      UUID usuarioId, UUID contaId, String identificador);

  @Modifying
  @Query(
      """
      UPDATE ItemImportado i SET i.identificador = CAST(i.id AS String)
      WHERE i.usuarioId = :usuarioId
      """)
  int anonimizarDoUsuario(@Param("usuarioId") UUID usuarioId);
}
