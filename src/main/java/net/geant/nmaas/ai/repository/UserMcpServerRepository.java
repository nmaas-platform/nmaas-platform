package net.geant.nmaas.ai.repository;

import net.geant.nmaas.ai.model.UserMcpServer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserMcpServerRepository extends JpaRepository<UserMcpServer, Long> {

    List<UserMcpServer> findByUserIdOrderByUpdatedAtDesc(Long userId);

    Optional<UserMcpServer> findByIdAndUserId(Long id, Long userId);

    List<UserMcpServer> findByUserIdAndEnabledTrue(Long userId);

    long countByUserIdAndEnabledTrue(Long userId);
}
