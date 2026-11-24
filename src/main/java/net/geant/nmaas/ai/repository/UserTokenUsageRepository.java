package net.geant.nmaas.mcp.repository;

import net.geant.nmaas.mcp.model.UserTokenUsage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.Optional;

public interface UserTokenUsageRepository extends JpaRepository<UserTokenUsage, Long> {

    Optional<UserTokenUsage> findByUserIdAndDate(Long userId, LocalDate date);
}