package net.geant.nmaas.ai.repository;

import net.geant.nmaas.ai.model.UserTokenUsage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.Optional;

public interface UserTokenUsageRepository extends JpaRepository<UserTokenUsage, Long> {

    Optional<UserTokenUsage> findByUserIdAndDate(Long userId, LocalDate date);
}
