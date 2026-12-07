package net.geant.nmaas.ai.repository;

import net.geant.nmaas.ai.model.ChatMessage;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {

    List<ChatMessage> findByUserIdOrderByIdAsc(Long userId);

    List<ChatMessage> findByUserIdOrderByIdDesc(Long userId, Pageable pageable);

    long countByUserId(Long userId);

    void deleteByUserId(Long userId);

    void deleteByUserIdAndIdNotIn(Long userId, Collection<Long> idsToKeep);

}
