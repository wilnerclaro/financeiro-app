package br.com.financeiro.api.usuario.repository;

import br.com.financeiro.api.usuario.entity.UsuarioIdentidade;
import br.com.financeiro.api.usuario.enums.ProvedorIdentidade;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UsuarioIdentidadeRepository extends JpaRepository<UsuarioIdentidade, UUID> {

  @Query(
      """
      SELECT i FROM UsuarioIdentidade i JOIN FETCH i.usuario
      WHERE i.provedor = :provedor AND i.sujeito = :sujeito
      """)
  Optional<UsuarioIdentidade> buscarComUsuario(
      @Param("provedor") ProvedorIdentidade provedor, @Param("sujeito") String sujeito);

  @Query("SELECT i FROM UsuarioIdentidade i WHERE i.usuario.id = :usuarioId")
  List<UsuarioIdentidade> buscarDoUsuario(@Param("usuarioId") UUID usuarioId);

  @Modifying
  @Query(
      """
      UPDATE UsuarioIdentidade i SET i.sujeito = CONCAT('excluida-', CAST(i.id AS String))
      WHERE i.usuario.id = :usuarioId
      """)
  int anonimizarDoUsuario(@Param("usuarioId") UUID usuarioId);
}
