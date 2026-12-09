package br.com.financeiro.api.autenticacao.repository;

import br.com.financeiro.api.autenticacao.entity.Sessao;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SessaoRepository extends JpaRepository<Sessao, UUID> {

  @Query(
      """
      SELECT COUNT(s) > 0 FROM Sessao s
      WHERE s.id = :sessaoId AND s.usuario.id = :usuarioId AND s.encerradaEm IS NULL
      """)
  boolean estaAberta(@Param("sessaoId") UUID sessaoId, @Param("usuarioId") UUID usuarioId);

  @Modifying
  @Query(
      """
      UPDATE Sessao s SET s.encerradaEm = :agora
      WHERE s.id = :sessaoId AND s.usuario.id = :usuarioId AND s.encerradaEm IS NULL
      """)
  int encerrar(
      @Param("sessaoId") UUID sessaoId,
      @Param("usuarioId") UUID usuarioId,
      @Param("agora") OffsetDateTime agora);

  @Modifying
  @Query(
      """
      UPDATE Sessao s SET s.encerradaEm = :agora
      WHERE s.usuario.id = :usuarioId AND s.encerradaEm IS NULL
      """)
  int encerrarTodas(@Param("usuarioId") UUID usuarioId, @Param("agora") OffsetDateTime agora);
}
