package net.geant.nmaas.scheduling;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.geant.nmaas.monitor.MonitorManager;
import net.geant.nmaas.monitor.MonitorService;
import net.geant.nmaas.monitor.ServiceType;
import net.geant.nmaas.monitor.model.MonitorEntryDto;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

@Component
@RequiredArgsConstructor
@Slf4j
public class MonitorScheduleInit implements InitializingBean {

    private final List<MonitorService> monitorServices;
    private final ScheduleManager scheduleManager;
    private final MonitorManager monitorManager;

    @Override
    @Transactional
    public void afterPropertiesSet() {
        Arrays.stream(ServiceType.values()).forEach(serviceType -> {
            Optional<MonitorService> service = monitorServices.stream()
                    .filter(s -> s.getServiceType().equals(serviceType))
                    .filter(MonitorService::schedulable)
                    .findFirst();
            if (service.isEmpty()) { // service not available in this deployment
                log.warn("Monitor service for {} not found or is not schedulable", serviceType);
                if (scheduleManager.jobExists(serviceType.toString())) { // remove job scheduled before the service became unavailable
                    log.info("Removing monitoring job of no longer schedulable service {}", serviceType);
                    scheduleManager.deleteJob(serviceType.toString());
                }
                return;
            }
            if (scheduleManager.jobExists(serviceType.toString())) { // if job exists
                return;
            }
            MonitorEntryDto monitorEntry;
            if (monitorManager.existsByServiceName(serviceType)) { // if entry exists
                monitorEntry = monitorManager.getMonitorEntries(serviceType.toString()); // read it from database
            } else {
                monitorEntry = serviceType.getDefaultMonitorEntry(); // if entry does not exist
                monitorManager.createMonitorEntry(monitorEntry); // create new default entry
            }
            scheduleManager.createJob(service.get(), monitorEntry);
        });
    }

}
