package net.geant.nmaas.portal.persistence.repositories;

import net.geant.nmaas.portal.persistence.entity.ExternalUserMapper;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ExternalUserMapperRepository extends JpaRepository<ExternalUserMapper, Long> {

    List<ExternalUserMapper> findByDomainIdOrderByPriorityAscIdAsc(Long domainId);

    List<ExternalUserMapper> findAllByOrderByPriorityAscIdAsc();

    List<ExternalUserMapper> findByEnabledTrueOrderByPriorityAscIdAsc();

}
