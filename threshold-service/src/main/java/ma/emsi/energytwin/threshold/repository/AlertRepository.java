package ma.emsi.energytwin.threshold.repository;

import ma.emsi.energytwin.threshold.entity.Alert;
import ma.emsi.energytwin.threshold.entity.AlertStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface AlertRepository extends JpaRepository<Alert, Long> {

    boolean existsByForecastIdAndThresholdId(UUID forecastId, Long thresholdId);

    Page<Alert> findByBuildingIdAndStatusOrderByRaisedAtDesc(String buildingId, AlertStatus status, Pageable pageable);

    Page<Alert> findByBuildingIdOrderByRaisedAtDesc(String buildingId, Pageable pageable);

    Page<Alert> findByStatusOrderByRaisedAtDesc(AlertStatus status, Pageable pageable);

    Page<Alert> findAllByOrderByRaisedAtDesc(Pageable pageable);
}

